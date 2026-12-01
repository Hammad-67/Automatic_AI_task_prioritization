#!/usr/bin/env python3
"""
Waypoint vs black box: how much accuracy does interpretability cost?

  pip install numpy scikit-learn matplotlib
  python waypoint_blackbox.py
  python waypoint_blackbox.py --seeds 10 --rounds 60 --waypoint-curves multirun_curves.csv

This script is OFFLINE. It does not call your Java app. It replays the same experiment as
waypoint_multirun.py (same seeds, same batches, same simulated managers) and compares four ways of
learning from the manager's corrections. Every method sees exactly the same five factors per task and
the same corrections, and is scored the same way: on each new batch BEFORE it has seen that batch's
correction (Kendall tau vs the manager; 1.0 = identical ranking).

  fixed      default weights, never learns (the control)
  waypoint   Waypoint's own rule re-implemented from the app: pairwise perceptron updates,
             step 0.02, weights clipped at 0.01 and renormalised, active after 20 reviewed items
  logreg     standard pairwise logistic regression on the same factors (linear, fully interpretable)
  gbm        gradient-boosted trees on pairs of tasks (a black box that can learn interactions
             and thresholds, so it CAN represent the non-linear manager)

Pass --waypoint-curves multirun_curves.csv (written by waypoint_multirun.py) to check this offline
re-implementation against your real app: the fixed curve should match the app's control curve
almost exactly, and the waypoint curve should track the app's learner curve. If it does not, the Java
learning rule differs from the spec (for example an extra update step) and the paper must describe
the Java version, not the spec.
"""
import argparse, csv, math, random, sys, time, warnings
from datetime import date, timedelta

import numpy as np
from sklearn.ensemble import GradientBoostingClassifier
from sklearn.linear_model import LogisticRegression

warnings.filterwarnings("ignore")

DEFAULT_W = np.array([0.35, 0.30, 0.15, 0.15, 0.05])  # deadline, value, stakeholder, dependency, effort
METHODS = ["fixed", "waypoint", "logreg", "gbm"]
LABELS = {"fixed": "fixed default weights", "waypoint": "Waypoint learner (linear, perceptron)",
          "logreg": "logistic regression (linear)", "gbm": "gradient boosting (black box)"}

T_CRIT = {1: 12.706, 2: 4.303, 3: 3.182, 4: 2.776, 5: 2.571, 6: 2.447, 7: 2.365, 8: 2.306, 9: 2.262,
          10: 2.228, 11: 2.201, 12: 2.179, 13: 2.160, 14: 2.145, 15: 2.131, 16: 2.120, 17: 2.110,
          18: 2.101, 19: 2.093, 20: 2.086, 25: 2.060, 29: 2.045}


# ------------------------------------------------------------------ small stats helpers
def mean(xs):
    xs = list(xs)
    return sum(xs) / len(xs) if xs else float("nan")


def stdev(xs):
    xs = list(xs)
    if len(xs) < 2:
        return 0.0
    m = mean(xs)
    return math.sqrt(sum((x - m) ** 2 for x in xs) / (len(xs) - 1))


def ci_half(xs):
    n = len(xs)
    if n < 2:
        return float("nan")
    t = 2.0 if n - 1 >= 30 else T_CRIT[max(k for k in T_CRIT if k <= n - 1)]
    return t * stdev(xs) / math.sqrt(n)


def kendall(engine_order, manager_order):
    pos = {x: i for i, x in enumerate(engine_order)}
    conc = disc = 0
    for i in range(len(manager_order)):
        for j in range(i + 1, len(manager_order)):
            if pos[manager_order[i]] < pos[manager_order[j]]:
                conc += 1
            else:
                disc += 1
    return (conc - disc) / (conc + disc) if conc + disc else 1.0


# ------------------------------------------------------------------ the simulated world
def batch_features(batch, today):
    max_e = max(t["effort"] for t in batch)
    max_b = max(t["blocking"] for t in batch)
    out = {}
    for t in batch:
        d = (t["dl"] - today).days
        out[t["id"]] = {"days": d, "urg": 1.0 if d <= 0 else (0.05 if d >= 90 else 1 - d / 90),
                        "bv": (t["bv"] - 1) / 9, "sp": (t["sp"] - 1) / 9,
                        "dep": t["blocking"] / max_b if max_b else 0.0, "eff": 1 - t["effort"] / max_e}
    return out


def manager_score(kind, f, w):
    if kind == "linear":
        return w[0] * f["urg"] + w[1] * f["bv"] + w[2] * f["sp"] + w[3] * f["dep"] + w[4] * f["eff"]
    return (0.55 * f["bv"] * f["sp"] + 0.25 * f["bv"] + 0.10 * f["dep"] + 0.10 * f["eff"]
            + (0.8 if f["days"] <= 7 else 0.0))


def order_by(ids, scores):
    return [ids[i] for i in sorted(range(len(ids)), key=lambda i: -scores[i])]  # stable, like the app


def default_scores(F):
    return np.round(F @ DEFAULT_W * 100, 2)


# ------------------------------------------------------------------ the learners
class WaypointLearner:
    """Re-implementation of the app rule: pairwise perceptron, lr 0.02, floor 0.01, renormalise."""
    def __init__(self, lr, activation):
        self.w, self.lr, self.activation, self.count = DEFAULT_W.copy(), lr, activation, 0

    def scores(self, F):
        return np.round(F @ (self.w if self.count >= self.activation else DEFAULT_W) * 100, 2)

    def update(self, F, mrank):
        n = len(F)
        for i in range(n):
            for j in range(n):
                if i == j or mrank[i] >= mrank[j]:
                    continue
                if F[i] @ self.w - F[j] @ self.w >= 0:
                    continue
                self.w = np.maximum(0.01, self.w + self.lr * (F[i] - F[j]))
        self.w = self.w / self.w.sum()
        self.count += n


class PairwiseLogReg:
    def __init__(self, activation, C=10.0):
        self.X, self.y, self.coef, self.activation, self.count, self.C = [], [], None, activation, 0, C

    def scores(self, F):
        if self.coef is None or self.count < self.activation:
            return default_scores(F)
        return F @ self.coef

    def update(self, F, mrank):
        n = len(F)
        for i in range(n):
            for j in range(i + 1, n):
                d, lab = F[i] - F[j], 1 if mrank[i] < mrank[j] else 0
                self.X += [d, -d]
                self.y += [lab, 1 - lab]
        self.count += n
        m = LogisticRegression(fit_intercept=False, C=self.C, max_iter=1000).fit(np.array(self.X), np.array(self.y))
        self.coef = m.coef_[0]


class PairwiseGBM:
    def __init__(self, activation, retrain_every, trees):
        self.X, self.y, self.model = [], [], None
        self.activation, self.count, self.every, self.trees, self.updates = activation, 0, retrain_every, trees, 0

    def scores(self, F):
        if self.model is None or self.count < self.activation:
            return default_scores(F)
        n = len(F)
        rows, idx = [], []
        for i in range(n):
            for j in range(n):
                if i != j:
                    rows.append(np.concatenate([F[i], F[j]]))
                    idx.append(i)
        p = self.model.predict_proba(np.array(rows))[:, 1]
        s = np.zeros(n)
        for k, i in enumerate(idx):
            s[i] += p[k]
        return s

    def update(self, F, mrank):
        n = len(F)
        for i in range(n):
            for j in range(i + 1, n):
                lab = 1 if mrank[i] < mrank[j] else 0
                self.X += [np.concatenate([F[i], F[j]]), np.concatenate([F[j], F[i]])]
                self.y += [lab, 1 - lab]
        self.count += n
        self.updates += 1
        if self.updates % self.every == 0 or self.model is None:
            self.model = GradientBoostingClassifier(n_estimators=self.trees, max_depth=3, learning_rate=0.1,
                                                    subsample=0.8, random_state=0).fit(np.array(self.X), np.array(self.y))


# ------------------------------------------------------------------ one run
def run_one(seed, a, kind, noise, mw):
    rnd = random.Random(seed)  # same call order as waypoint_multirun.py => identical batches
    today = date.today()
    learners = {"waypoint": WaypointLearner(a.wp_lr, a.activation), "logreg": PairwiseLogReg(a.activation),
                "gbm": PairwiseGBM(a.activation, a.gbm_retrain_every, a.gbm_trees)}
    taus = {m: [] for m in METHODS}
    for r in range(1, a.rounds + 1):
        batch = [dict(id=f"r{r}-t{i}", dl=today + timedelta(days=rnd.randint(-2, 120)),
                      bv=rnd.randint(1, 10), sp=rnd.randint(1, 10),
                      effort=float(rnd.randint(1, 13)), blocking=rnd.randint(0, 5))
                 for i in range(a.batch_size)]
        feats = batch_features(batch, today)
        truth = {i: manager_score(kind, f, mw) + rnd.gauss(0, noise) for i, f in feats.items()}
        manager_order = sorted(truth, key=truth.get, reverse=True)
        ids = [t["id"] for t in batch]
        F = np.array([[feats[i]["urg"], feats[i]["bv"], feats[i]["sp"], feats[i]["dep"], feats[i]["eff"]] for i in ids])
        taus["fixed"].append(kendall(order_by(ids, default_scores(F)), manager_order))
        for m, L in learners.items():
            taus[m].append(kendall(order_by(ids, L.scores(F)), manager_order))
        rank_of = {x: k + 1 for k, x in enumerate(manager_order)}
        mrank = [rank_of[i] for i in ids]
        for L in learners.values():
            L.update(F, mrank)
    wl, lr_ = learners["waypoint"].w, learners["logreg"].coef
    return taus, wl, lr_ / lr_.sum() if lr_ is not None and lr_.sum() != 0 else lr_


def load_app_curves(path):
    out = {}
    with open(path) as f:
        for row in csv.DictReader(f):
            out.setdefault(row["config"], {})[int(row["round"])] = (float(row["learner_mean"]), float(row["control_mean"]))
    return out


# ------------------------------------------------------------------ main
def main():
    p = argparse.ArgumentParser(description="Waypoint vs black-box comparison (offline)")
    p.add_argument("--seeds", type=int, default=10)
    p.add_argument("--rounds", type=int, default=60)
    p.add_argument("--batch-size", type=int, default=8)
    p.add_argument("--configs", default="linear:0,linear:0.1,nonlinear:0,nonlinear:0.1")
    p.add_argument("--manager-weights", default="0.15,0.50,0.20,0.10,0.05")
    p.add_argument("--wp-lr", type=float, default=0.02, help="Waypoint pairwise learning rate (Java app: 0.02)")
    p.add_argument("--activation", type=int, default=20, help="reviewed items before learned scoring is used")
    p.add_argument("--gbm-retrain-every", type=int, default=2, help="retrain the black box every N reviewed batches")
    p.add_argument("--gbm-trees", type=int, default=100)
    p.add_argument("--smooth", type=int, default=3, help="moving-average window for the plot only")
    p.add_argument("--waypoint-curves", default=None, help="multirun_curves.csv from your real app, to validate this re-implementation")
    p.add_argument("--out-prefix", default="blackbox")
    a = p.parse_args()

    mw = [float(x) for x in a.manager_weights.split(",")]
    mw = [x / sum(mw) for x in mw]
    configs = []
    for c in a.configs.split(","):
        kind, noise = c.split(":")
        configs.append((kind, float(noise)))
    app = load_app_curves(a.waypoint_curves) if a.waypoint_curves else {}

    k = min(10, max(1, a.rounds // 3))
    wins_ = [(1, min(10, a.rounds)), (min(11, a.rounds), min(30, a.rounds)), (min(31, a.rounds), a.rounds)]
    summary, curve_rows, plot_data = [], [], {}
    t0 = time.time()
    print(f"{len(configs)} configs x {a.seeds} seeds x {a.rounds} rounds; black box retrains every "
          f"{a.gbm_retrain_every} batches. Expect a few minutes.\n")

    for ci, (kind, noise) in enumerate(configs, 1):
        name = f"{kind}, noise {noise}"
        runs = []
        for seed in range(1, a.seeds + 1):
            runs.append(run_one(seed, a, kind, noise, mw))
            print(f"  [{ci}/{len(configs)}] {name}: seed {seed}/{a.seeds} "
                  f"(last-{k} tau: " + "  ".join(f"{m} {mean(runs[-1][0][m][-k:]):+.2f}" for m in METHODS) + ")")
        taus = {m: [r[0][m] for r in runs] for m in METHODS}          # [seed][round]
        mean_c = {m: [mean(taus[m][s][i] for s in range(a.seeds)) for i in range(a.rounds)] for m in METHODS}
        sd_c = {m: [stdev(taus[m][s][i] for s in range(a.seeds)) for i in range(a.rounds)] for m in METHODS}
        last = {m: [mean(taus[m][s][-k:]) for s in range(a.seeds)] for m in METHODS}

        print(f"\n=== {name} ===")
        print(f"{'method':40}" + "".join(f"rounds {lo}-{hi:<4}" .ljust(16) for lo, hi in wins_) + f"last {k} (mean +/- sd)")
        for m in METHODS:
            cells = "".join(f"{mean(mean(taus[m][s][lo - 1:hi]) for s in range(a.seeds)):+.3f}".ljust(16) for lo, hi in wins_)
            print(f"{LABELS[m]:40}{cells}{mean(last[m]):+.3f} +/- {stdev(last[m]):.3f}")
            summary.append([name, m, *[round(mean(mean(taus[m][s][lo - 1:hi]) for s in range(a.seeds)), 4) for lo, hi in wins_],
                            round(mean(last[m]), 4), round(stdev(last[m]), 4)])
        print("  paired differences over the last rounds (same seeds), mean [95% CI], seeds first method wins:")
        for x, y in [("waypoint", "fixed"), ("logreg", "waypoint"), ("gbm", "waypoint"), ("gbm", "logreg")]:
            d = [u - v for u, v in zip(last[x], last[y])]
            h = ci_half(d)
            print(f"    {x:9} - {y:9} {mean(d):+.3f} [{mean(d) - h:+.3f}, {mean(d) + h:+.3f}]   "
                  f"{sum(1 for v in d if v > 0)}/{len(d)}")
        wl = np.mean([r[1] for r in runs], axis=0)
        lg = np.mean([r[2] for r in runs if r[2] is not None], axis=0)
        names = "deadline value stakeholder dependency effort"
        print(f"  learned weights ({names}):")
        print(f"    waypoint {np.round(wl, 2)}   logreg {np.round(lg, 2)}" +
              (f"   hidden manager {np.round(mw, 2)}" if kind == "linear" else "   (non-linear manager: no true weights)"))

        if name in app:
            aps = app[name]
            rs = [r for r in range(1, a.rounds + 1) if r in aps]
            if rs:
                dc = mean(abs(mean_c["fixed"][r - 1] - aps[r][1]) for r in rs)
                dl = mean(abs(mean_c["waypoint"][r - 1] - aps[r][0]) for r in rs)
                print(f"  CHECK vs your app: mean |offline fixed - app control| = {dc:.3f}   "
                      f"mean |offline waypoint - app learner| = {dl:.3f}")
        print()

        for i in range(a.rounds):
            curve_rows.append([name, i + 1] + [round(v, 4) for m in METHODS for v in (mean_c[m][i], sd_c[m][i])])
        plot_data[name] = (mean_c, sd_c)

    with open(f"{a.out_prefix}_summary.csv", "w", newline="") as f:
        wr = csv.writer(f)
        wr.writerow(["config", "method", *[f"rounds_{lo}_{hi}" for lo, hi in wins_], f"last{k}_mean", f"last{k}_sd"])
        wr.writerows(summary)
    with open(f"{a.out_prefix}_curves.csv", "w", newline="") as f:
        wr = csv.writer(f)
        wr.writerow(["config", "round"] + [f"{m}_{s}" for m in METHODS for s in ("mean", "sd")])
        wr.writerows(curve_rows)
    print(f"saved {a.out_prefix}_summary.csv and {a.out_prefix}_curves.csv ({time.time() - t0:.0f}s)")

    try:
        import matplotlib
        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        cols = 2 if len(plot_data) > 1 else 1
        fig, axes = plt.subplots(math.ceil(len(plot_data) / cols), cols, figsize=(6.4 * cols, 4.1 * math.ceil(len(plot_data) / cols)), squeeze=False)
        style = {"fixed": ("#888888", "--"), "waypoint": ("#2E6E62", "-"), "logreg": ("#C98A3B", "-"), "gbm": ("#6C63A8", "-")}
        sm = lambda ys: [mean(ys[max(0, i - a.smooth + 1):i + 1]) for i in range(len(ys))]
        for ax, (name, (mc, sc)) in zip(axes.flat, plot_data.items()):
            xs = list(range(1, a.rounds + 1))
            for m in METHODS:
                col, ls = style[m]
                ax.plot(xs, sm(mc[m]), color=col, linestyle=ls, linewidth=2, label=LABELS[m])
            if name in app:
                ax.plot([r for r in xs if r in app[name]], sm([app[name][r][0] for r in xs if r in app[name]]),
                        color="black", linestyle=":", linewidth=1.5, label="your Java app (learner)")
            ax.set_title(name, fontsize=10)
            ax.set_xlabel("round (one corrected batch per round)")
            ax.set_ylabel("Kendall tau vs manager")
            ax.set_ylim(0, 1.05)
            ax.grid(alpha=0.3)
        axes.flat[0].legend(fontsize=7.5, loc="lower right")
        for ax in list(axes.flat)[len(plot_data):]:
            ax.axis("off")
        fig.suptitle(f"Accuracy vs number of corrections, mean over {a.seeds} seeds (moving average {a.smooth})", fontsize=11)
        fig.tight_layout()
        fig.savefig(f"{a.out_prefix}_plot.png", dpi=170)
        print(f"saved {a.out_prefix}_plot.png")
    except ImportError:
        print("(pip install matplotlib to also get the plot)")

    print("\nHow to read this:"
          "\n - Compare the early window (few corrections) with the late window (many): the early window shows"
          "\n   data efficiency, the late window shows how high each method can go."
          "\n - The price of interpretability is the late-round gap 'gbm - waypoint', with its 95% interval."
          "\n   Negative or near zero means the explainable model gives up nothing; positive means it costs accuracy."
          "\n - 'logreg - waypoint' tells you whether a standard linear fit would serve better than the perceptron rule."
          "\n - If you passed --waypoint-curves, check the CHECK lines: values near 0.000 mean this script faithfully"
          "\n   reproduces your app; large values mean the Java learner differs from the spec."
          "\n - All of this holds for the simulated managers only; real people may behave differently.")


if __name__ == "__main__":
    main()
