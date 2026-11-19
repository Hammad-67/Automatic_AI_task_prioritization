#!/usr/bin/env python3
"""
Waypoint evaluation harness (standard library only; matplotlib optional for a plot).

  python waypoint_eval.py checks   --base http://localhost:8080 --admin-secret HAMMAD
  python waypoint_eval.py learning --base http://localhost:8080 --admin-secret HAMMAD
  python waypoint_eval.py search   --base http://localhost:8080 --admin-secret HAMMAD

checks    pass/fail tests: auth, tenant isolation, hand-calculated scores, inference rules
learning  does the learned-weight model get closer to a (simulated) manager over time?
search    keyword vs paraphrase accuracy of the knowledge search (hit@3, recall@3, MRR)

Each run creates fresh tenants, so it never touches your real data.
If your API uses different field names, edit the small helpers near the top.
"""
import argparse, csv, json, math, random, sys, uuid, urllib.parse, urllib.request, urllib.error
from datetime import date, timedelta


# ----------------------------------------------------------------------------- HTTP helpers
class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")

    def call(self, method, path, body=None, key=None, headers=None):
        url = self.base + path
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(url, data=data, method=method)
        req.add_header("Content-Type", "application/json")
        if key:
            req.add_header("X-Api-Key", key)
        for k, v in (headers or {}).items():
            req.add_header(k, v)
        try:
            with urllib.request.urlopen(req, timeout=30) as r:
                raw, status = r.read().decode("utf-8"), r.status
        except urllib.error.HTTPError as e:
            raw, status = e.read().decode("utf-8", "replace"), e.code
        except urllib.error.URLError as e:
            sys.exit(f"Cannot reach {url}: {e.reason}\nIs the server running?")
        try:
            return status, (json.loads(raw) if raw else None)
        except ValueError:
            return status, raw


def create_tenant(api, secret, name):
    name = f"{name}-{uuid.uuid4().hex[:6]}"   # unique every time, so repeated runs never collide
    status, body = api.call("POST", "/api/v1/admin/tenants", {"name": name},
                            headers={"X-Admin-Secret": secret})
    if status != 200 or not isinstance(body, dict):
        sys.exit(f"Could not create tenant (HTTP {status}): {body}\n"
                 "Was the server started with the same ADMIN_BOOTSTRAP_SECRET?")
    return body["tenantId"], body["apiKey"]


def fv(v):
    return {"value": v, "status": "PROVIDED"}


def make_item(id, title="task", deadline=None, bv=None, sp=None, effort=None, desc=None,
              blocked_by=None, blocking=0, custom=None):
    d = {"id": id, "title": title, "type": "TASK", "status": "TODO", "blockingCount": blocking}
    if deadline is not None:
        d["deadline"] = fv(deadline.isoformat() if isinstance(deadline, date) else deadline)
    if bv is not None:
        d["businessValue"] = fv(bv)
    if sp is not None:
        d["stakeholderPriority"] = fv(sp)
    if effort is not None:
        d["effortEstimate"] = fv(effort)
    if desc is not None:
        d["description"] = desc
    if blocked_by:
        d["blockedByIds"] = blocked_by
    if custom:
        d["customFields"] = custom
    return d


def prioritize(api, tenant, key, items):
    return api.call("POST", "/api/v1/prioritize", {"tenantId": tenant, "items": items}, key=key)


def by_id(resp):
    return {it["workItem"]["id"]: it for it in resp["items"]}


# ----------------------------------------------------------------------------- metrics
def kendall(engine_order, manager_order):
    """Return (tau, pairwise_accuracy) between two orderings of the same ids."""
    pos = {x: i for i, x in enumerate(engine_order)}
    conc = disc = 0
    for i in range(len(manager_order)):
        for j in range(i + 1, len(manager_order)):
            if pos[manager_order[i]] < pos[manager_order[j]]:
                conc += 1
            else:
                disc += 1
    total = conc + disc
    return ((conc - disc) / total, conc / total) if total else (1.0, 1.0)


def mean(xs):
    return sum(xs) / len(xs) if xs else float("nan")


# ----------------------------------------------------------------------------- 1) checks
class Checker:
    def __init__(self):
        self.results = []

    def check(self, name, ok, detail=""):
        self.results.append((name, ok))
        print(("  PASS  " if ok else "  FAIL  ") + name + ("" if ok or not detail else f"\n          -> {detail}"))

    def near(self, name, actual, expected, tol=0.06):
        ok = actual is not None and abs(actual - expected) <= tol
        self.check(name, ok, f"expected {expected} (+/-{tol}), got {actual}")


def run_checks(api, secret):
    c = Checker()
    ta, ka = create_tenant(api, secret, "eval-A")
    tb, kb = create_tenant(api, secret, "eval-B")
    today = date.today()

    print("\n[1] Authentication and tenant isolation")
    s, _ = api.call("POST", "/api/v1/prioritize", {"tenantId": ta, "items": []})
    c.check("no API key -> 401", s == 401, f"got {s}")
    s, _ = api.call("POST", "/api/v1/prioritize", {"tenantId": ta, "items": []}, key="pmo_wrong")
    c.check("wrong API key -> 401", s == 401, f"got {s}")
    s, _ = api.call("POST", "/api/v1/prioritize", {"tenantId": tb, "items": []}, key=ka)
    c.check("tenant A key used with tenant B id -> 403", s == 403, f"got {s}")
    s, _ = api.call("POST", "/api/v1/admin/tenants", {"name": "x"}, headers={"X-Admin-Secret": "nope"})
    c.check("admin endpoint with wrong secret -> 403", s == 403, f"got {s}")
    s, _ = api.call("OPTIONS", "/api/v1/prioritize", headers={
        "Origin": "http://localhost:5500", "Access-Control-Request-Method": "POST",
        "Access-Control-Request-Headers": "x-api-key,content-type"})
    c.check("CORS preflight passes without an API key", s in (200, 204), f"got {s}")
    s, r = prioritize(api, ta, ka, [])
    c.check("empty batch with valid key -> 200", s == 200, f"got {s}")

    print("\n[2] Scoring math (hand-calculated, no deadlines, all other fields provided)")
    # Deadline missing -> urgency 0.2 -> 7.0 points.  bv/stakeholder 9 -> (9-1)/9 = 0.889.
    # Efforts equal the batch max -> favorability 0.  No blocking -> 0.
    # A = 7.0 + 26.67 + 13.33 = 47.0     B (3/3) = 7.0 + 6.67 + 3.33 = 17.0
    A = make_item("sA", bv=9, sp=9, effort=3)
    B = make_item("sB", bv=3, sp=3, effort=3)
    s, r = prioritize(api, ta, ka, [A, B])
    if s != 200:
        c.check("scoring request succeeded", False, f"HTTP {s}: {r}")
    else:
        m = by_id(r)
        c.near("item A total score = 47.0", m["sA"]["result"]["score"], 47.0)
        c.near("item B total score = 17.0", m["sB"]["result"]["score"], 17.0)
        c.check("A ranked 1, B ranked 2", m["sA"]["result"]["rank"] == 1 and m["sB"]["result"]["rank"] == 2)
        fb = m["sA"]["result"]["factorBreakdown"]
        c.near("A deadline contribution = 7.0", fb.get("deadlineUrgency"), 7.0)
        c.near("A business-value contribution = 26.67", fb.get("businessValue"), 26.67)
        c.near("A stakeholder contribution = 13.33", fb.get("stakeholderPriority"), 13.33)
        total = sum(fb.values())
        c.near("factor breakdown sums to the total score", total, m["sA"]["result"]["score"], 0.1)
        c.check("new tenant starts on the rule-based scorer",
                str(m["sA"]["result"].get("scoringMethod", "")).startswith("rule"),
                f"scoringMethod={m['sA']['result'].get('scoringMethod')}")

    print("\n[3] Deadline urgency (35 points at weight 0.35)")
    items = [make_item("dOver", deadline=today - timedelta(days=2), bv=5, sp=5, effort=3),
             make_item("dMid", deadline=today + timedelta(days=45), bv=5, sp=5, effort=3),
             make_item("dFar", deadline=today + timedelta(days=365), bv=5, sp=5, effort=3)]
    s, r = prioritize(api, ta, ka, items)
    if s == 200:
        m = by_id(r)
        c.near("overdue -> 35.0 points", m["dOver"]["result"]["factorBreakdown"]["deadlineUrgency"], 35.0)
        c.near("45 days out -> 17.5 points", m["dMid"]["result"]["factorBreakdown"]["deadlineUrgency"], 17.5, 0.5)
        c.near("365 days out -> 1.75 points", m["dFar"]["result"]["factorBreakdown"]["deadlineUrgency"], 1.75, 0.1)
    else:
        c.check("deadline request succeeded", False, f"HTTP {s}: {r}")

    print("\n[4] Missing-field inference rules")
    D = today + timedelta(days=30)
    items = [
        make_item("iHigh", desc="This fixes a critical security outage affecting checkout."),
        make_item("iLow", desc="Minor cosmetic cleanup of the settings page."),
        make_item("iExec", custom={"stakeholderRole": "Executive sponsor"}),
        make_item("iProv", deadline=D, bv=6, sp=6, effort=5.0),
        make_item("iEffort", desc=" ".join(["word"] * 30)),
        make_item("iBlocker"),
        make_item("iBlocked", deadline=D, blocked_by=["iBlocker"], bv=5, sp=5, effort=3),
        make_item("iParent", custom={"parentDeadline": (today + timedelta(days=60)).isoformat()}),
        make_item("iNone"),
    ]
    s, r = prioritize(api, ta, ka, items)
    if s != 200:
        c.check("inference request succeeded", False, f"HTTP {s}: {r}")
    else:
        m = by_id(r)
        g = lambda i, f: m[i]["workItem"].get(f) or {}
        c.check("critical/security keywords -> business value 8, INFERRED",
                g("iHigh", "businessValue").get("value") == 8 and g("iHigh", "businessValue").get("status") == "INFERRED",
                str(g("iHigh", "businessValue")))
        c.check("cosmetic/minor keywords -> business value 3",
                g("iLow", "businessValue").get("value") == 3, str(g("iLow", "businessValue")))
        c.check("executive stakeholder role -> priority 9",
                g("iExec", "stakeholderPriority").get("value") == 9, str(g("iExec", "stakeholderPriority")))
        c.check("provided fields are never overwritten",
                all(g("iProv", f).get("status") == "PROVIDED" for f in
                    ("deadline", "businessValue", "stakeholderPriority", "effortEstimate")))
        c.near("30-word description -> effort 2.0", g("iEffort", "effortEstimate").get("value"), 2.0, 0.01)
        c.check("blocker inherits the deadline of the item it blocks",
                g("iBlocker", "deadline").get("status") == "INFERRED" and g("iBlocker", "deadline").get("value") == D.isoformat(),
                str(g("iBlocker", "deadline")))
        c.check("parentDeadline custom field is used for the deadline",
                g("iParent", "deadline").get("status") == "INFERRED", str(g("iParent", "deadline")))
        c.check("no signal -> deadline stays MISSING (not invented)",
                g("iNone", "deadline").get("status") == "MISSING", str(g("iNone", "deadline")))
        c.check("every inferred value carries confidence and rationale",
                all(f.get("confidence") is not None and f.get("rationale")
                    for it in m.values() for f in (it["workItem"].get(n) or {} for n in
                    ("deadline", "businessValue", "stakeholderPriority", "effortEstimate"))
                    if f.get("status") == "INFERRED"))

    print("\n[5] Knowledge module: isolation")
    entry = {"tenantId": ta, "workItemId": "w1", "title": "Isolation probe entry",
             "stepsFollowed": "alpha step", "issuesFaced": "zebra issue", "solutionsUsed": "zebra fix", "tags": "probe"}
    s, _ = api.call("POST", "/api/v1/knowledge", entry, key=ka)
    c.check("tenant A can create a knowledge entry", s in (200, 201), f"got {s}")
    s, res = api.call("GET", f"/api/v1/knowledge/search?tenantId={ta}&q=zebra", key=ka)
    found = s == 200 and "Isolation probe entry" in json.dumps(res)
    c.check("tenant A finds its own entry", found, f"HTTP {s}: {str(res)[:120]}")
    s, res = api.call("GET", f"/api/v1/knowledge/search?tenantId={tb}&q=zebra", key=kb)
    c.check("tenant B does NOT see tenant A's entry",
            s == 200 and "Isolation probe entry" not in json.dumps(res), f"HTTP {s}: {str(res)[:120]}")
    s, _ = api.call("GET", f"/api/v1/knowledge/search?tenantId={tb}&q=zebra", key=ka)
    c.check("A's key searching as tenant B -> 403", s == 403, f"got {s}")
    s, _ = api.call("POST", "/api/v1/knowledge", dict(entry, tenantId=tb), key=ka)
    c.check("A's key creating an entry for tenant B -> 403", s == 403, f"got {s}")

    passed = sum(1 for _, ok in c.results if ok)
    print(f"\n==== {passed}/{len(c.results)} checks passed ====")
    for name, ok in c.results:
        if not ok:
            print("  failed:", name)
    return 0 if passed == len(c.results) else 1


# ----------------------------------------------------------------------------- 2) learning
def run_learning(api, secret, rounds, batch_size, noise, seed, mgr_weights, out_csv):
    rnd = random.Random(seed)
    w = [x / sum(mgr_weights) for x in mgr_weights]
    tl, kl = create_tenant(api, secret, "eval-learner")
    tc, kc = create_tenant(api, secret, "eval-control")
    today = date.today()
    print("Hidden manager weights [deadline, value, stakeholder, dependency, effort]:",
          [round(x, 2), ] if False else [round(x, 2) for x in w])
    print("Engine defaults                                                          : [0.35, 0.3, 0.15, 0.15, 0.05]\n")

    rows, switch_round = [], None
    for r in range(1, rounds + 1):
        batch = [dict(id=f"r{r}-t{i}", dl=today + timedelta(days=rnd.randint(-2, 120)),
                      bv=rnd.randint(1, 10), sp=rnd.randint(1, 10),
                      effort=float(rnd.randint(1, 13)), blocking=rnd.randint(0, 5))
                 for i in range(batch_size)]
        max_e = max(t["effort"] for t in batch)
        max_b = max(t["blocking"] for t in batch)

        def feats(t):
            d = (t["dl"] - today).days
            urg = 1.0 if d <= 0 else (0.05 if d >= 90 else 1 - d / 90)
            return [urg, (t["bv"] - 1) / 9, (t["sp"] - 1) / 9,
                    t["blocking"] / max_b if max_b else 0.0, 1 - t["effort"] / max_e]

        truth = {t["id"]: sum(a * b for a, b in zip(w, feats(t))) + rnd.gauss(0, noise) for t in batch}
        manager_order = sorted(truth, key=truth.get, reverse=True)
        payload = [make_item(t["id"], deadline=t["dl"], bv=t["bv"], sp=t["sp"], effort=t["effort"],
                             blocking=t["blocking"]) for t in batch]

        sl, rl = prioritize(api, tl, kl, payload)
        sc, rc = prioritize(api, tc, kc, payload)
        if sl != 200 or sc != 200:
            sys.exit(f"prioritize failed: learner HTTP {sl}, control HTTP {sc}")
        order = lambda resp: [i["workItem"]["id"] for i in sorted(resp["items"], key=lambda i: i["result"]["rank"])]
        tau_l, pw_l = kendall(order(rl), manager_order)
        tau_c, pw_c = kendall(order(rc), manager_order)
        top_l = len(set(order(rl)[:3]) & set(manager_order[:3])) / 3
        top_c = len(set(order(rc)[:3]) & set(manager_order[:3])) / 3
        method = rl.get("scoringMethod", "?")
        if switch_round is None and not str(method).startswith("rule"):
            switch_round = r

        # the simulated manager now corrects the learner's ranking (control gets no feedback)
        rank_of = {x: i + 1 for i, x in enumerate(manager_order)}
        decisions = [{"workItemId": x, "managerRank": rank_of[x],
                      "reviewStatus": "CONFIRMED" if order(rl).index(x) + 1 == rank_of[x] else "OVERRIDDEN"}
                     for x in order(rl)]
        s, _ = api.call("POST", "/api/v1/review", {"tenantId": tl, "batchId": rl["batchId"], "decisions": decisions}, key=kl)
        if s != 200:
            sys.exit(f"review failed with HTTP {s}")
        rows.append([r, round(tau_l, 4), round(tau_c, 4), round(pw_l, 4), round(pw_c, 4), top_l, top_c, method])
        if r == 1 or r % 5 == 0:
            print(f"round {r:3d}  tau learner {tau_l:+.2f}  control {tau_c:+.2f}   top-3 {top_l:.2f}/{top_c:.2f}   scorer={method}")

    with open(out_csv, "w", newline="") as f:
        wr = csv.writer(f)
        wr.writerow(["round", "tau_learner", "tau_control", "pairwise_learner", "pairwise_control",
                     "top3_learner", "top3_control", "scoring_method"])
        wr.writerows(rows)

    k = min(10, max(1, rounds // 3))
    first = lambda col: mean([x[col] for x in rows[:k]])
    last = lambda col: mean([x[col] for x in rows[-k:]])
    print(f"\n==== summary (first {k} rounds vs last {k} rounds) ====")
    print(f"Kendall tau   learner: {first(1):+.3f} -> {last(1):+.3f}     control: {first(2):+.3f} -> {last(2):+.3f}")
    print(f"pairwise acc  learner: {first(3):.3f} -> {last(3):.3f}     control: {first(4):.3f} -> {last(4):.3f}")
    print(f"top-3 overlap learner: {first(5):.3f} -> {last(5):.3f}     control: {first(6):.3f} -> {last(6):.3f}")
    print(f"learned-weight scorer first used in round: {switch_round}")
    print(f"per-round data saved to {out_csv}")
    print("Read it like this: the control never learns, so any gap that opens between learner and control "
          "is caused by the feedback loop. A flat learner line means the learning rate is too small or the "
          "update is not doing what it should - a finding worth reporting either way.")
    try:
        import matplotlib
        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        xs = [x[0] for x in rows]
        plt.figure(figsize=(8, 4.5))
        plt.plot(xs, [x[1] for x in rows], label="learner (gets feedback)", linewidth=2)
        plt.plot(xs, [x[2] for x in rows], label="control (fixed weights)", linewidth=2, linestyle="--")
        if switch_round:
            plt.axvline(switch_round, color="gray", linestyle=":", label="learned weights activate")
        plt.xlabel("round (one batch + one manager review per round)")
        plt.ylabel("Kendall tau vs simulated manager")
        plt.legend(); plt.grid(alpha=0.3); plt.tight_layout()
        plt.savefig(out_csv.replace(".csv", ".png"), dpi=160)
        print("plot saved to", out_csv.replace(".csv", ".png"))
    except ImportError:
        print("(install matplotlib to get a plot: pip install matplotlib)")
    return 0


# ----------------------------------------------------------------------------- 3) search
CORPUS = [
    ("Deploy Payment Gateway", "Configured merchant account, set API keys in environment, deployed container to staging, ran sandbox transactions", "Webhook timeout when the gateway called our callback endpoint", "Increased webhook handler timeout and made handler idempotent with a queue", "payment,deployment,webhook"),
    ("Refund flow integration", "Implemented refund endpoint, mapped transaction ids, added audit log", "Duplicate refunds issued on retry", "Added idempotency key on refund requests", "payment,refund"),
    ("Payment gateway SSL certificate renewal", "Generated new CSR, installed certificate on load balancer", "Handshake failure after renewal", "Installed the intermediate certificate chain", "payment,ssl"),
    ("Migrate reporting database to new cluster", "Took snapshot, restored on new cluster, switched connection string", "Slow queries after migration", "Rebuilt indexes and updated table statistics", "database,migration"),
    ("Add column to orders table without downtime", "Added nullable column, backfilled in batches, then added constraint", "Table lock blocked writes", "Used batched backfill and online schema change", "database,schema"),
    ("Fix deadlock in inventory updates", "Enabled deadlock logging, traced conflicting transactions", "Two services updated rows in different order", "Standardized lock ordering across services", "database,deadlock"),
    ("Set up CI pipeline with GitHub Actions", "Wrote workflow yaml, cached maven dependencies, added test stage", "Pipeline took twenty minutes", "Enabled dependency caching and parallel test jobs", "ci,github"),
    ("Docker image build failing in pipeline", "Reproduced build locally, inspected Dockerfile layers", "Out of memory during maven build", "Increased runner memory and used a multi-stage build", "docker,ci"),
    ("Automate release tagging", "Added semantic version script, triggered on merge to main", "Tags created twice", "Guarded script with an existing tag check", "release,automation"),
    ("Implement JWT login", "Created login endpoint, signed tokens, added filter", "Tokens rejected after server restart", "Moved signing key to configuration instead of random generation", "auth,jwt"),
    ("Password reset email not delivered", "Checked mail logs, verified SMTP credentials", "Emails landed in spam", "Configured SPF and DKIM records for the sender domain", "auth,email"),
    ("Fix CORS error in browser dashboard", "Inspected network tab, reviewed server headers", "Preflight request blocked", "Allowed OPTIONS requests and custom headers in CORS config", "cors,frontend"),
]
TITLES = [e[0] for e in CORPUS]
KEYWORD_QUERIES = [("webhook timeout", [0]), ("idempotency", [1]), ("certificate", [2]), ("indexes", [3]),
                   ("deadlock", [5]), ("caching", [6]), ("memory", [7]), ("JWT", [9]), ("DKIM", [10]),
                   ("CORS", [11]), ("payment", [0, 1, 2]), ("docker", [7])]
PARAPHRASE_QUERIES = [  # deliberately share NO content words with the entry they should find
    ("provider notification answered slowly", [0]),
    ("customer billed twice repeat attempt", [1]),
    ("expired https credential broke secure connection", [2]),
    ("lookups became sluggish following relocation machines", [3]),
    ("concurrent operations freezing mutually", [5]),
    ("compilation crashed insufficient RAM", [7]),
    ("sessions invalidated whenever application reboots", [9]),
    ("verification messages ending up junk folder", [10]),
    ("page refused talking foreign origin", [11]),
]


def run_search(api, secret):
    t, k = create_tenant(api, secret, "eval-search")
    for i, (title, steps, issues, sols, tags) in enumerate(CORPUS):
        s, b = api.call("POST", "/api/v1/knowledge", {"tenantId": t, "workItemId": f"w{i}", "title": title,
                        "stepsFollowed": steps, "issuesFaced": issues, "solutionsUsed": sols, "tags": tags}, key=k)
        if s not in (200, 201):
            sys.exit(f"could not create knowledge entry (HTTP {s}): {b}")
    print(f"Loaded {len(CORPUS)} knowledge entries.\n")

    def evaluate(label, queries):
        hits, recalls, rrs = [], [], []
        for q, rel in queries:
            if label == "paraphrase":
                for i in rel:
                    text = " ".join(CORPUS[i][:4]).lower()
                    leaked = [w for w in q.lower().split() if len(w) >= 4 and w in text]
                    if leaked:
                        print(f"  WARNING: query {q!r} shares {leaked} with its target - not a pure paraphrase")
            s, res = api.call("GET", f"/api/v1/knowledge/search?tenantId={t}&q={urllib.parse.quote(q)}", key=k)
            if s != 200:
                sys.exit(f"search failed (HTTP {s}): {res}")
            if isinstance(res, dict):
                res = next((v for v in res.values() if isinstance(v, list)), [])
            titles = [r.get("title") for r in res]
            relevant = {TITLES[i] for i in rel}
            top3 = titles[:3]
            got = len(relevant & set(top3))
            rank = next((i + 1 for i, x in enumerate(titles) if x in relevant), None)
            hits.append(1.0 if got else 0.0)
            recalls.append(got / len(relevant))
            rrs.append(1 / rank if rank else 0.0)
            print(f"  {'OK  ' if got else 'MISS'}  {q!r:58} top: {top3[:2]}")
        print(f"  -> {label}: hit@3 {mean(hits):.2f}   recall@3 {mean(recalls):.2f}   MRR {mean(rrs):.2f}\n")
        return mean(hits)

    print("Keyword queries (words that literally appear in the entries)")
    evaluate("keyword", KEYWORD_QUERIES)
    print("Paraphrase queries (same meaning, different words - needs semantic search)")
    evaluate("paraphrase", PARAPHRASE_QUERIES)
    print(f"How to read this: with {len(CORPUS)} entries and one relevant entry per query, picking 3 at random "
          f"gives hit@3 of about {3 / len(CORPUS):.2f}. A keyword engine should score near that on the paraphrase "
          "group, because the queries share no words with the answers. A real semantic search (embeddings in "
          "EmbeddingService) should score far above it. Re-run after you implement semantic search and compare.")
    return 0


# ----------------------------------------------------------------------------- main
def main():
    p = argparse.ArgumentParser(description="Waypoint evaluation harness")
    p.add_argument("command", choices=["checks", "learning", "search"])
    p.add_argument("--base", default="http://localhost:8080")
    p.add_argument("--admin-secret", required=True, help="the ADMIN_BOOTSTRAP_SECRET the server was started with")
    p.add_argument("--rounds", type=int, default=60)
    p.add_argument("--batch-size", type=int, default=8)
    p.add_argument("--noise", type=float, default=0.0, help="manager inconsistency (std-dev added to the manager's score)")
    p.add_argument("--seed", type=int, default=42)
    p.add_argument("--manager-weights", default="0.15,0.50,0.20,0.10,0.05",
                   help="hidden weights: deadline,value,stakeholder,dependency,effort")
    p.add_argument("--out", default="learning_results.csv")
    a = p.parse_args()
    api = Api(a.base)
    if a.command == "checks":
        sys.exit(run_checks(api, a.admin_secret))
    if a.command == "learning":
        sys.exit(run_learning(api, a.admin_secret, a.rounds, a.batch_size, a.noise, a.seed,
                              [float(x) for x in a.manager_weights.split(",")], a.out))
    sys.exit(run_search(api, a.admin_secret))


if __name__ == "__main__":
    main()
