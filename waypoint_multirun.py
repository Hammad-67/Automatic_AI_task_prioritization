#!/usr/bin/env python3
"""
Waypoint multi-seed learning experiment.

  python waypoint_multirun.py --base http://localhost:8080 --admin-secret HAMMAD
  python waypoint_multirun.py --admin-secret HAMMAD --seeds 10 --rounds 60 \
         --configs linear:0,linear:0.1,nonlinear:0,nonlinear:0.1

Needs waypoint_eval.py in the same folder (it reuses its helpers). Standard library only;
matplotlib is optional (for the plot).

For every configuration and every seed, a LEARNER tenant (gets the simulated manager's
corrections) and a CONTROL tenant (never gets feedback) see the same batches. We measure how
closely each tenant's ranking matches the simulated manager (Kendall tau, higher is better).

Managers:
  linear     scores tasks with a fixed weighted sum of the same five factors the engine uses
             (the "easy" case: the learner can in principle match it exactly)
  nonlinear  a firefighting manager: anything due within 7 days jumps the queue, and value and
             stakeholder importance interact (value x stakeholder). A weighted sum cannot
             represent this exactly, so the learner has a ceiling below 1.0 (the realistic case)
Config format is  manager:noise  where noise is the std-dev of random inconsistency added to the
manager's scores (0 = perfectly consistent, 0.1 = often changes their mind on close calls).
"""
import argparse, csv, math, random, sys, time
from datetime import timedelta, date

from waypoint_eval import Api, create_tenant, make_item, prioritize, kendall, mean

T_CRIT = {1: 12.706, 2: 4.303, 3: 3.182, 4: 2.776, 5: 2.571, 6: 2.447, 7: 2.365, 8: 2.306, 9: 2.262,
          10: 2.228, 11: 2.201, 12: 2.179, 13: 2.160, 14: 2.145, 15: 2.131, 16: 2.120, 17: 2.110,
          18: 2.101, 19: 2.093, 20: 2.086, 25: 2.060, 29: 2.045}


def tcrit(df):
    if df >= 30:
        return 2.0
    return T_CRIT[max(k for k in T_CRIT if k <= df)]  # nearest lower df = slightly conservative


def stdev(xs):
    if len(xs) < 2:
        return 0.0
    m = mean(xs)
    return math.sqrt(sum((x - m) ** 2 for x in xs) / (len(xs) - 1))


def sign_test_p(wins, n):
    """Two-sided exact sign test (ties removed by the caller)."""
    if n == 0:
        return 1.0
    k = max(wins, n - wins)
    return min(1.0, 2 * sum(math.comb(n, i) for i in range(k, n + 1)) / 2 ** n)


def batch_features(batch, today):
    max_e = max(t["effort"] for t in batch)
    max_b = max(t["blocking"] for t in batch)
    out = {}
    for t in batch:
        d = (t["dl"] - today).days
        out[t["id"]] = {
            "days": d,
            "urg": 1.0 if d <= 0 else (0.05 if d >= 90 else 1 - d / 90),
            "bv": (t["bv"] - 1) / 9,
            "sp": (t["sp"] - 1) / 9,
            "dep": t["blocking"] / max_b if max_b else 0.0,
            "eff": 1 - t["effort"] / max_e,
        }
    return out


def manager_score(kind, f, w):
    if kind == "linear":
        return w[0] * f["urg"] + w[1] * f["bv"] + w[2] * f["sp"] + w[3] * f["dep"] + w[4] * f["eff"]
    # nonlinear: firefighting + interaction + a small preference for quick wins and blockers
    return (0.55 * f["bv"] * f["sp"] + 0.25 * f["bv"] + 0.10 * f["dep"] + 0.10 * f["eff"]
            + (0.8 if f["days"] <= 7 else 0.0))


def run_one(api, secret, seed, rounds, batch_size, kind, noise, w):
    rnd = random.Random(seed)
    tl, kl = create_tenant(api, secret, f"mr-learner-{kind}-{seed}")
    tc, kc = create_tenant(api, secret, f"mr-control-{kind}-{seed}")
    today = date.today()
    taus_l, taus_c, switch = [], [], None
    for r in range(1, rounds + 1):
        batch = [dict(id=f"r{r}-t{i}", dl=today + timedelta(days=rnd.randint(-2, 120)),
                      bv=rnd.randint(1, 10), sp=rnd.randint(1, 10),
                      effort=float(rnd.randint(1, 13)), blocking=rnd.randint(0, 5))
                 for i in range(batch_size)]
        feats = batch_features(batch, today)
        truth = {i: manager_score(kind, f, w) + rnd.gauss(0, noise) for i, f in feats.items()}
        manager_order = sorted(truth, key=truth.get, reverse=True)
        payload = [make_item(t["id"], deadline=t["dl"], bv=t["bv"], sp=t["sp"], effort=t["effort"],
                             blocking=t["blocking"]) for t in batch]
        sl, rl = prioritize(api, tl, kl, payload)
        sc, rc = prioritize(api, tc, kc, payload)
        if sl != 200 or sc != 200:
            sys.exit(f"prioritize failed (learner HTTP {sl}, control HTTP {sc})")
        order = lambda resp: [i["workItem"]["id"] for i in sorted(resp["items"], key=lambda i: i["result"]["rank"])]
        eo_l, eo_c = order(rl), order(rc)
        taus_l.append(kendall(eo_l, manager_order)[0])
        taus_c.append(kendall(eo_c, manager_order)[0])
        if switch is None and not str(rl.get("scoringMethod", "")).startswith("rule"):
            switch = r
        rank_of = {x: i + 1 for i, x in enumerate(manager_order)}
        decisions = [{"workItemId": x, "managerRank": rank_of[x],
                      "reviewStatus": "CONFIRMED" if eo_l.index(x) + 1 == rank_of[x] else "OVERRIDDEN"} for x in eo_l]
        s, _ = api.call("POST", "/api/v1/review", {"tenantId": tl, "batchId": rl["batchId"], "decisions": decisions}, key=kl)
        if s != 200:
            sys.exit(f"review failed with HTTP {s}")
    return taus_l, taus_c, switch


def main():
    p = argparse.ArgumentParser(description="Waypoint multi-seed learning experiment")
    p.add_argument("--base", default="http://localhost:8080")
    p.add_argument("--admin-secret", required=True)
    p.add_argument("--seeds", type=int, default=10)
    p.add_argument("--rounds", type=int, default=60)
    p.add_argument("--batch-size", type=int, default=8)
    p.add_argument("--configs", default="linear:0,linear:0.1,nonlinear:0,nonlinear:0.1")
    p.add_argument("--manager-weights", default="0.15,0.50,0.20,0.10,0.05",
                   help="used by the linear manager: deadline,value,stakeholder,dependency,effort")
    p.add_argument("--out-prefix", default="multirun")
    a = p.parse_args()

    api = Api(a.base)
    w = [float(x) for x in a.manager_weights.split(",")]
    w = [x / sum(w) for x in w]
    configs = []
    for c in a.configs.split(","):
        kind, noise = c.split(":")
        if kind not in ("linear", "nonlinear"):
            sys.exit(f"unknown manager type {kind!r} (use linear or nonlinear)")
        configs.append((kind, float(noise)))

    k = min(10, max(1, a.rounds // 3))
    summary_rows, curve_rows, plot_data = [], [], {}
    t0 = time.time()
    print(f"{len(configs)} configs x {a.seeds} seeds x {a.rounds} rounds "
          f"(batch size {a.batch_size}). This can take a few minutes.\n")

    for ci, (kind, noise) in enumerate(configs, 1):
        name = f"{kind}, noise {noise}"
        runs = []
        for seed in range(1, a.seeds + 1):
            runs.append(run_one(api, a.admin_secret, seed, a.rounds, a.batch_size, kind, noise, w))
            print(f"  [{ci}/{len(configs)}] {name}: seed {seed}/{a.seeds} done "
                  f"(last-{k} tau learner {mean(runs[-1][0][-k:]):+.2f}, control {mean(runs[-1][1][-k:]):+.2f})")
        l_first = [mean(r[0][:k]) for r in runs]
        l_last = [mean(r[0][-k:]) for r in runs]
        c_first = [mean(r[1][:k]) for r in runs]
        c_last = [mean(r[1][-k:]) for r in runs]
        diff = [x - y for x, y in zip(l_last, c_last)]
        wins = sum(1 for d in diff if d > 0)
        n_nonzero = sum(1 for d in diff if d != 0)
        half = tcrit(len(diff) - 1) * stdev(diff) / math.sqrt(len(diff)) if len(diff) > 1 else float("nan")
        switches = sorted(r[2] for r in runs if r[2] is not None)
        med_switch = switches[len(switches) // 2] if switches else None
        summary_rows.append([name, f"{mean(l_first):+.3f}", f"{mean(l_last):+.3f} +/- {stdev(l_last):.3f}",
                             f"{mean(c_first):+.3f}", f"{mean(c_last):+.3f} +/- {stdev(c_last):.3f}",
                             f"{mean(diff):+.3f} [{mean(diff) - half:+.3f}, {mean(diff) + half:+.3f}]",
                             f"{wins}/{len(diff)}", f"{sign_test_p(wins, n_nonzero):.4f}", med_switch])
        mean_curve = lambda idx: [mean([r[idx][i] for r in runs]) for i in range(a.rounds)]
        sd_curve = lambda idx: [stdev([r[idx][i] for r in runs]) for i in range(a.rounds)]
        ml, sl_, mc, sc_ = mean_curve(0), sd_curve(0), mean_curve(1), sd_curve(1)
        for i in range(a.rounds):
            curve_rows.append([name, i + 1, round(ml[i], 4), round(sl_[i], 4), round(mc[i], 4), round(sc_[i], 4)])
        plot_data[name] = (ml, sl_, mc, sc_, med_switch)

    header = ["config", f"learner first{k}", f"learner last{k} (mean+/-sd)", f"control first{k}",
              f"control last{k} (mean+/-sd)", "paired diff last (learner-control) [95% CI]",
              "seeds learner wins", "sign-test p", "median activation round"]
    print("\n==== results (Kendall tau vs simulated manager; 1.0 = identical ranking) ====")
    for row in summary_rows:
        print(f"\n{row[0]}")
        for h, v in zip(header[1:], row[1:]):
            print(f"   {h:46} {v}")

    with open(f"{a.out_prefix}_summary.csv", "w", newline="") as f:
        wr = csv.writer(f)
        wr.writerow(header)
        wr.writerows(summary_rows)
    with open(f"{a.out_prefix}_curves.csv", "w", newline="") as f:
        wr = csv.writer(f)
        wr.writerow(["config", "round", "learner_mean", "learner_sd", "control_mean", "control_sd"])
        wr.writerows(curve_rows)
    print(f"\nsaved {a.out_prefix}_summary.csv and {a.out_prefix}_curves.csv  ({time.time() - t0:.0f}s)")

    try:
        import matplotlib
        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        cols = 2 if len(plot_data) > 1 else 1
        rows_n = math.ceil(len(plot_data) / cols)
        fig, axes = plt.subplots(rows_n, cols, figsize=(6.2 * cols, 4 * rows_n), squeeze=False)
        for ax, (name, (ml, sl_, mc, sc_, sw)) in zip(axes.flat, plot_data.items()):
            xs = list(range(1, a.rounds + 1))
            ax.plot(xs, ml, label="learner (gets feedback)", linewidth=2)
            ax.fill_between(xs, [m - s for m, s in zip(ml, sl_)], [m + s for m, s in zip(ml, sl_)], alpha=0.18)
            ax.plot(xs, mc, label="control (fixed weights)", linewidth=2, linestyle="--")
            ax.fill_between(xs, [m - s for m, s in zip(mc, sc_)], [m + s for m, s in zip(mc, sc_)], alpha=0.18)
            if sw:
                ax.axvline(sw, color="gray", linestyle=":", label="learned weights activate")
            ax.set_title(name, fontsize=10)
            ax.set_xlabel("round"); ax.set_ylabel("Kendall tau vs manager")
            ax.set_ylim(-0.1, 1.05); ax.grid(alpha=0.3)
        axes.flat[0].legend(fontsize=8, loc="lower right")
        for ax in list(axes.flat)[len(plot_data):]:
            ax.axis("off")
        fig.suptitle(f"Waypoint learning experiment: mean +/- 1 sd over {a.seeds} seeds", fontsize=11)
        fig.tight_layout()
        fig.savefig(f"{a.out_prefix}_plot.png", dpi=170)
        print(f"saved {a.out_prefix}_plot.png")
    except ImportError:
        print("(pip install matplotlib to also get the plot)")

    print("\nHow to read this:"
          "\n - 'paired diff' is learner minus control for the same seed. If its 95% interval stays above 0 and the"
          "\n   learner wins nearly every seed, the feedback loop is doing real work."
          "\n - The linear manager is the easy case. The non-linear manager shows what happens when the engine's"
          "\n   formula cannot fully represent how the manager thinks - expect a ceiling below 1.0."
          "\n - Simulated managers are consistent rule-followers. Real people are not, so report this as evidence"
          "\n   that the mechanism works, not that it will match real managers.")


if __name__ == "__main__":
    main()
