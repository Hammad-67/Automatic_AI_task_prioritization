#!/usr/bin/env python3
"""
Waypoint pre-integration tests (standard library only; needs waypoint_eval.py in the same folder).

  python waypoint_eval_extra.py properties --admin-secret HAMMAD
  python waypoint_eval_extra.py robustness --admin-secret HAMMAD
  python waypoint_eval_extra.py load       --admin-secret HAMMAD
  python waypoint_eval_extra.py inference  --admin-secret HAMMAD --csv deep_se.csv --project usergrid

properties  behaviour rules the scorer should obey: repeatable, order-independent, monotonic, bounded,
            and how much one task's score depends on the other tasks in the batch (rank reversal)
robustness  odd and hostile input: must never crash, hang, leak stack traces or return nonsense scores;
            plus security probes (injection, path traversal, cross-tenant file access, upload limits)
load        latency versus batch size, concurrent requests, tenant isolation and concurrent reviews
inference   accuracy of the missing-field guesses on REAL issues (story points / priority labels)

PASS/FAIL lines are hard rules. INFO lines are findings: read them, they are not necessarily bugs.
"""
import argparse, csv, json, math, random, re, statistics, sys, threading, time, urllib.request, urllib.error, uuid
from concurrent.futures import ThreadPoolExecutor
from datetime import date, timedelta

from waypoint_eval import Api, create_tenant, make_item, prioritize, by_id, kendall, fv


def mean(xs):
    xs = list(xs)
    return sum(xs) / len(xs) if xs else float("nan")

LEAK_MARKERS = ["Exception", "at com.", "at java.", "org.springframework", "Traceback", "stackTrace", "\tat "]


# ----------------------------------------------------------------------------- shared helpers
def raw(base, method, path, body=None, headers=None, timeout=20):
    """HTTP call that never raises. status 0 means no valid HTTP response (crash, reset, timeout)."""
    data = body.encode() if isinstance(body, str) else body
    req = urllib.request.Request(base.rstrip("/") + path, data=data, method=method)
    for k, v in (headers or {}).items():
        req.add_header(k, v)
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, r.read().decode("utf-8", "replace"), time.time() - t0
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", "replace"), time.time() - t0
    except Exception as e:
        return 0, f"{type(e).__name__}: {e}", time.time() - t0


def jh(key=None, **more):
    h = {"Content-Type": "application/json"}
    if key:
        h["X-Api-Key"] = key
    h.update(more)
    return h


class Report:
    def __init__(self):
        self.passed = self.failed = self.info = 0

    def check(self, name, cond, detail=""):
        if cond:
            self.passed += 1
            print(f"  PASS  {name}")
        else:
            self.failed += 1
            print(f"  FAIL  {name}" + (f"\n          -> {detail}" if detail else ""))

    def note(self, name, detail=""):
        self.info += 1
        print(f"  INFO  {name}" + (f"\n          -> {detail}" if detail else ""))

    def summary(self):
        print(f"\n==== {self.passed} passed, {self.failed} failed, {self.info} findings to read ====")
        return 1 if self.failed else 0


def gen_batch(rnd, n, today, prefix="p"):
    return [dict(id=f"{prefix}{i}", dl=today + timedelta(days=rnd.randint(-5, 120)), bv=rnd.randint(1, 10),
                 sp=rnd.randint(1, 10), effort=float(rnd.randint(1, 13)), blocking=rnd.randint(0, 5)) for i in range(n)]


def payload(batch):
    return [make_item(t["id"], deadline=t["dl"], bv=t["bv"], sp=t["sp"], effort=t["effort"], blocking=t["blocking"])
            for t in batch]


def scores_of(api, tenant, key, batch):
    s, r = prioritize(api, tenant, key, payload(batch))
    if s != 200:
        sys.exit(f"prioritize failed (HTTP {s}): {str(r)[:200]}")
    m = by_id(r)
    return {i: m[i]["result"]["score"] for i in m}, {i: m[i]["result"]["rank"] for i in m}


def pct(xs, p):
    s = sorted(xs)
    return s[min(len(s) - 1, int(round((len(s) - 1) * p)))]


# ----------------------------------------------------------------------------- 1) properties
def run_properties(api, secret, trials, seed):
    rep, rnd, today = Report(), random.Random(seed), date.today()
    t, k = create_tenant(api, secret, "extra-props")
    allscores = []

    print("\n[1] Same input twice gives the same output")
    bad = 0
    for _ in range(15):
        b = gen_batch(rnd, 10, today)
        s1, r1 = scores_of(api, t, k, b)
        s2, r2 = scores_of(api, t, k, b)
        allscores += list(s1.values())
        if max(abs(s1[i] - s2[i]) for i in s1) > 0.011 or r1 != r2:
            bad += 1
    rep.check("repeatable (15 batches)", bad == 0, f"{bad} batches gave different results on a repeat call")

    print("\n[2] Input order does not matter")
    bad = 0
    for _ in range(15):
        b = gen_batch(rnd, 10, today)
        s1, _r = scores_of(api, t, k, b)
        sh = b[:]
        rnd.shuffle(sh)
        s2, r2 = scores_of(api, t, k, sh)
        order = sorted(r2, key=r2.get)
        sc_sorted = [s2[i] for i in order]
        if max(abs(s1[i] - s2[i]) for i in s1) > 0.011 or any(a < b_ - 0.011 for a, b_ in zip(sc_sorted, sc_sorted[1:])):
            bad += 1
    rep.check("order-independent (15 shuffled batches)", bad == 0, f"{bad} batches changed with input order")

    print("\n[3] Improving one factor never lowers that task's own score")
    viol, tested = {}, {}
    for _ in range(trials):
        b = gen_batch(rnd, 8, today)
        i = rnd.randrange(len(b))
        factor = rnd.choice(["bv", "sp", "deadline", "blocking", "effort"])
        mod = [dict(x) for x in b]
        x = mod[i]
        if factor == "bv" and x["bv"] < 10:
            x["bv"] += 1
        elif factor == "sp" and x["sp"] < 10:
            x["sp"] += 1
        elif factor == "deadline":
            x["dl"] = x["dl"] - timedelta(days=10)
        elif factor == "blocking":
            x["blocking"] += 1
        elif factor == "effort" and x["effort"] > 1:
            x["effort"] -= 1.0
        else:
            continue
        before, _ = scores_of(api, t, k, b)
        after, _ = scores_of(api, t, k, mod)
        allscores += list(before.values()) + list(after.values())
        tested[factor] = tested.get(factor, 0) + 1
        if after[b[i]["id"]] < before[b[i]["id"]] - 0.011:
            viol[factor] = viol.get(factor, 0) + 1
    rep.check(f"monotonic in every factor ({sum(tested.values())} trials)", not viol,
              f"violations by factor: {viol} of {tested}")

    print("\n[4] Scores stay within 0-100 and are finite")
    rep.check("all observed scores in [0, 100]", all(math.isfinite(s) and -0.01 <= s <= 100.01 for s in allscores),
              f"min {min(allscores):.2f}, max {max(allscores):.2f}")

    print("\n[5] FINDING: does one task's score depend on the OTHER tasks in the batch?")
    flips_add, flips_ext, flips_rm, n_pairs, n = [], [], [], 45, 10
    for _ in range(trials):
        b = gen_batch(rnd, n, today)
        s0, r0 = scores_of(api, t, k, b)
        base_order = sorted(r0, key=r0.get)

        def discordant(new_rank):
            new_order = [i for i in sorted(new_rank, key=new_rank.get) if i in r0]
            pos = {x: j for j, x in enumerate(new_order)}
            return sum(1 for a in range(n) for c in range(a + 1, n) if pos[base_order[a]] > pos[base_order[c]])

        extra = gen_batch(rnd, 1, today, "x")[0]
        _s, r1 = scores_of(api, t, k, b + [extra])
        flips_add.append(discordant(r1))
        ext = dict(extra, effort=max(x["effort"] for x in b) * 3 + 10, blocking=max(x["blocking"] for x in b) * 3 + 5)
        _s, r2 = scores_of(api, t, k, b + [ext])
        flips_ext.append(discordant(r2))
        drop = rnd.randrange(n)
        rest = [x for j, x in enumerate(b) if j != drop]
        _s, r3 = scores_of(api, t, k, rest)
        base_wo = [x for x in base_order if x != b[drop]["id"]]
        pos = {x: j for j, x in enumerate(sorted(r3, key=r3.get))}
        flips_rm.append(sum(1 for a in range(len(base_wo)) for c in range(a + 1, len(base_wo)) if pos[base_wo[a]] > pos[base_wo[c]]))
    share = lambda xs: 100 * sum(1 for v in xs if v > 0) / len(xs)
    rep.note("adding an ordinary task changes the relative order of existing tasks",
             f"in {share(flips_add):.0f}% of batches (mean {mean(flips_add):.2f} of {n_pairs} pairs swapped)")
    rep.note("adding a task with unusually large effort / many blockers",
             f"in {share(flips_ext):.0f}% of batches (mean {mean(flips_ext):.2f} pairs swapped)")
    rep.note("removing a task",
             f"in {share(flips_rm):.0f}% of batches (mean {mean(flips_rm):.2f} pairs swapped)")
    if max(flips_add + flips_ext + flips_rm) > 0:
        print("          Meaning: effort and dependency scores are scaled by the largest value in the CURRENT batch,\n"
              "          so a task's score can change when unrelated tasks are added or removed (rank reversal).\n"
              "          A real backlog changes daily, so before integrating, consider fixed caps (e.g. effort capped\n"
              "          at 13, blockers capped at 5) so existing rankings stay stable.")
    return rep.summary()


# ----------------------------------------------------------------------------- 2) robustness
def mk(**over):
    d = {"id": "r1", "title": "edge case", "type": "TASK", "status": "TODO", "businessValue": fv(5),
         "stakeholderPriority": fv(5), "effortEstimate": fv(3.0), "deadline": fv(date.today().isoformat())}
    d.update(over)
    return d


def run_robustness(api, secret, big_mb):
    base, rep = api.base, Report()
    t, k = create_tenant(api, secret, "extra-robust")
    tb_, kb_ = create_tenant(api, secret, "extra-robust-b")
    body = lambda items, **x: json.dumps({"tenantId": t, "items": items, **x})
    cases = []
    for field in ("businessValue", "stakeholderPriority"):
        for v in (0, -5, 11, 1000, 3.7, "abc", None):
            cases.append((f"{field} = {v!r}", "POST", body([mk(**{field: fv(v)})]), None))
    for v in (0, -3, 1e12, "abc"):
        cases.append((f"effortEstimate = {v!r}", "POST", body([mk(effortEstimate=fv(v))]), None))
    for v in ("not-a-date", "2026-13-45", "1900-01-01", "9999-12-31", 20260101):
        cases.append((f"deadline = {v!r}", "POST", body([mk(deadline=fv(v))]), None))
    no_id = mk()
    no_id.pop("id")
    cases += [
        ("items = null", "POST", json.dumps({"tenantId": t, "items": None}), None),
        ("items is a string", "POST", json.dumps({"tenantId": t, "items": "oops"}), None),
        ("items = [null]", "POST", body([None]), None),
        ("item without id", "POST", body([no_id]), None),
        ("duplicate ids in one batch", "POST", body([mk(), mk()]), None),
        ("empty id", "POST", body([mk(id="")]), None),
        ("null title", "POST", body([mk(title=None)]), None),
        ("100,000-character title", "POST", body([mk(title="x" * 100000)]), None),
        ("1 MB description", "POST", body([mk(description="y" * 1_000_000)]), None),
        ("unicode / emoji / right-to-left title", "POST", body([mk(title="\u0645\u0647\u0645\u0629 \u0639\u0627\u062c\u0644\u0629 \U0001F525 \u202e test")]), None),
        ("task blocked by itself", "POST", body([mk(blockedByIds=["r1"])]), None),
        ("two tasks blocking each other", "POST", body([mk(id="a", blockedByIds=["b"]), mk(id="b", blockedByIds=["a"])]), None),
        ("blocked by unknown id", "POST", body([mk(blockedByIds=["nope"])]), None),
        ("negative blockingCount", "POST", body([mk(blockingCount=-4)]), None),
        ("huge blockingCount", "POST", body([mk(blockingCount=10 ** 9)]), None),
        ("unknown type", "POST", body([mk(type="BANANA")]), None),
        ("unknown status", "POST", body([mk(status="BANANA")]), None),
        ("unknown extra field", "POST", body([mk(foo={"nested": [1, 2, 3]})]), None),
        ("nested customFields", "POST", body([mk(customFields={"a": {"b": 1}})]), None),
        ("malformed JSON", "POST", '{"tenantId":', None),
        ("empty body", "POST", "", None),
        ("JSON array as root", "POST", "[]", None),
        ("missing tenantId", "POST", json.dumps({"items": [mk()]}), None),
        ("Content-Type text/plain", "POST", body([mk()]), {"Content-Type": "text/plain"}),
        ("GET on /prioritize", "GET", None, None),
        ("PUT on /prioritize", "PUT", body([mk()]), None),
        ("DELETE on /prioritize", "DELETE", None, None),
    ]

    print("\n[1] Odd input: must answer 200 or 4xx, never crash, hang, leak internals or return nonsense")
    for name, method, data, hdr in cases:
        status, text, dt = raw(base, method, "/api/v1/prioritize", data, hdr or jh(k))
        problem = None
        if status == 0 or status >= 500:
            problem = f"HTTP {status}: {text[:140]}"
        elif dt > 10:
            problem = f"took {dt:.1f}s"
        elif any(m in text for m in LEAK_MARKERS):
            problem = f"response leaks internals: {text[:140]}"
        elif status == 200:
            try:
                for it in json.loads(text).get("items", []):
                    sc = it["result"]["score"]
                    if not (math.isfinite(sc) and -0.01 <= sc <= 100.01):
                        problem = f"invalid score {sc}"
            except Exception as e:
                problem = f"unparseable 200 response ({type(e).__name__})"
        rep.check(f"{name}  [HTTP {status}]", problem is None, problem)
    s, _ = prioritize(api, t, k, [mk()])
    rep.check("server still healthy after all of the above", s == 200, f"HTTP {s}")

    print("\n[2] Security probes on the knowledge module")
    entry = {"tenantId": t, "workItemId": "w1", "title": "Probe entry", "stepsFollowed": "alpha beta",
             "issuesFaced": "gamma", "solutionsUsed": "delta", "tags": "probe"}
    s, e = api.call("POST", "/api/v1/knowledge", entry, key=k)
    entry_id = (e.get("id") or e.get("knowledgeEntryId")) if isinstance(e, dict) else None
    if s not in (200, 201):
        rep.note("knowledge endpoint not available, skipping knowledge probes", f"HTTP {s}")
    else:
        for q in ["' OR '1'='1", "\"; DROP TABLE tenant; --", "1; SELECT * FROM tenant", "x" * 5000]:
            s2, text, _ = raw(base, "GET", f"/api/v1/knowledge/search?tenantId={t}&q={urllib.request.quote(q)}", None, jh(k))
            ok = s2 < 500 and s2 != 0 and not any(m in text for m in LEAK_MARKERS)
            try:
                leaked_all = s2 == 200 and "Probe entry" in text
            except Exception:
                leaked_all = False
            rep.check(f"search with injection-style query {q[:20]!r}", ok and not leaked_all,
                      f"HTTP {s2}; returned the unrelated entry: {leaked_all}")
        for q in ["%", "_"]:
            s2, text, _ = raw(base, "GET", f"/api/v1/knowledge/search?tenantId={t}&q={urllib.request.quote(q)}", None, jh(k))
            if s2 == 200 and "Probe entry" in text:
                rep.note(f"search for {q!r} matches everything", "wildcard characters are not escaped; minor, but worth escaping")
        xss = dict(entry, title="<script>alert(1)</script>", stepsFollowed="xss probe")
        s3, _ = api.call("POST", "/api/v1/knowledge", xss, key=k)
        rep.note("HTML in titles is stored and returned unchanged" if s3 in (200, 201) else "HTML title rejected",
                 "make sure every dashboard view renders text, never innerHTML / dangerouslySetInnerHTML")

        if entry_id:
            def upload(name, content, key=k, eid=entry_id):
                parts = f"----wp{uuid.uuid4().hex}"
                data = (f'--{parts}\r\nContent-Disposition: form-data; name="file"; filename="{name}"\r\n'
                        f'Content-Type: text/plain\r\n\r\n').encode() + content + f"\r\n--{parts}--\r\n".encode()
                return raw(base, "POST", f"/api/v1/knowledge/{eid}/attachments", data,
                           {"Content-Type": f"multipart/form-data; boundary={parts}", "X-Api-Key": key})
            s4, text, _ = upload("probe.txt", b"hello")
            if s4 == 404:
                rep.note("attachment endpoint not found, skipping upload probes")
            else:
                rep.check("normal upload accepted", s4 in (200, 201), f"HTTP {s4}: {text[:120]}")
                for fname in ["../../evil.txt", "..\\..\\evil.txt", "a" * 300 + ".txt", "x.exe"]:
                    s5, text, _ = upload(fname, b"data")
                    bad = s5 == 0 or s5 >= 500 or "../" in text or "..\\" in text or any(m in text for m in LEAK_MARKERS)
                    rep.check(f"upload with filename {fname[:24]!r}", not bad, f"HTTP {s5}: {text[:140]}")
                s6, text, dt = upload("big.bin", b"0" * (big_mb * 1024 * 1024))
                rep.check(f"{big_mb} MB upload handled cleanly (HTTP {s6})", s6 != 0 and s6 < 500, text[:140])
            for label, tid in [("own tenantId", tb_), ("the owner's tenantId", t), ("no tenantId", None)]:
                path = f"/api/v1/knowledge/{entry_id}" + (f"?tenantId={tid}" if tid else "")
                s7, text, _ = raw(base, "GET", path, None, jh(kb_))
                rep.check(f"another tenant cannot read the entry (using {label})",
                          not (s7 == 200 and "Probe entry" in text), f"HTTP {s7} returned the owner's data")
            s8, text, _ = raw(base, "GET", f"/api/v1/knowledge/{entry_id}?tenantId={t}", None, jh(k))
            for url in re.findall(r'"(/[^"\s]*(?:attachment|download|file)[^"\s]*)"', text)[:2]:
                s9, t9, _ = raw(base, "GET", url, None, jh(kb_))
                rep.check(f"another tenant cannot download {url[:40]}", s9 in (401, 403, 404), f"HTTP {s9}")

    print("\n[3] Other probes")
    with ThreadPoolExecutor(max_workers=10) as ex:
        codes = list(ex.map(lambda _: raw(base, "POST", "/api/v1/prioritize", "{}", jh("pmo_wrong"))[0], range(150)))
    rep.note("150 rapid requests with a wrong API key",
             f"{codes.count(429)} were rate-limited (429), {codes.count(401)} answered 401. "
             + ("No rate limiting: key guessing is only limited by key length." if 429 not in codes else "Rate limiting is active."))
    return rep.summary()


# ----------------------------------------------------------------------------- 3) load
def run_load(api, secret, sizes, threads, seed):
    base, rep, rnd, today = api.base, Report(), random.Random(seed), date.today()
    t, k = create_tenant(api, secret, "extra-load")

    print("\n[1] Latency versus batch size (median of 3 runs, milliseconds)")
    print(f"  {'tasks':>6} {'prioritize':>12} {'review':>12}")
    prev = None
    for n in sizes:
        b = gen_batch(rnd, n, today)
        times, resp = [], None
        for _ in range(3):
            s, text, dt = raw(base, "POST", "/api/v1/prioritize", json.dumps({"tenantId": t, "items": payload(b)}), jh(k), timeout=120)
            if s != 200:
                rep.check(f"prioritize {n} tasks", False, f"HTTP {s}: {text[:120]}")
                break
            times.append(dt)
            resp = json.loads(text)
        if not times:
            continue
        n_items = len(resp["items"])
        decisions = [{"workItemId": i["workItem"]["id"], "managerRank": n_items - i["result"]["rank"] + 1,
                      "reviewStatus": "OVERRIDDEN"} for i in resp["items"]]  # reversed: every pair disagrees
        s, text, rdt = raw(base, "POST", "/api/v1/review", json.dumps({"tenantId": t, "batchId": resp["batchId"], "decisions": decisions}), jh(k), timeout=300)
        pm = statistics.median(times) * 1000
        print(f"  {n:>6} {pm:>12.0f} {rdt * 1000:>12.0f}" + ("" if s == 200 else f"   (review HTTP {s})"))
        if prev and prev[1] > 0 and prev[2] > 0:
            print(f"         growth vs {prev[0]} tasks: prioritize x{pm / prev[1]:.1f}, review x{rdt * 1000 / prev[2]:.1f} "
                  f"(size grew x{n / prev[0]:.1f}; growth well above that means quadratic cost)")
        prev = (n, pm, rdt * 1000)
        rep.check(f"{n} tasks prioritized and reviewed without error", s == 200)

    print(f"\n[2] {threads} concurrent clients, 10 requests each, 50 tasks per request, one tenant")
    b50 = payload(gen_batch(rnd, 50, today))
    def one(_):
        return raw(base, "POST", "/api/v1/prioritize", json.dumps({"tenantId": t, "items": b50}), jh(k), timeout=60)
    t0 = time.time()
    with ThreadPoolExecutor(max_workers=threads) as ex:
        out = list(ex.map(one, range(threads * 10)))
    wall = time.time() - t0
    lat = [o[2] * 1000 for o in out]
    errs = [o for o in out if o[0] != 200]
    print(f"  {len(out)} requests in {wall:.1f}s = {len(out) / wall:.0f} req/s;  latency p50 {pct(lat, .5):.0f} ms, p95 {pct(lat, .95):.0f} ms, max {max(lat):.0f} ms")
    rep.check("no errors under concurrency", not errs, f"{len(errs)} failed, first: HTTP {errs[0][0]} {errs[0][1][:100]}" if errs else "")

    print("\n[3] Tenant isolation under concurrency (4 tenants at once, each with its own id prefix)")
    tenants = [create_tenant(api, secret, f"extra-iso-{j}") for j in range(4)]
    def iso(args):
        j, rep_no = args
        tid, key = tenants[j]
        items = payload(gen_batch(random.Random(j * 100 + rep_no), 20, today, prefix=f"T{j}_"))
        s, text, _ = raw(base, "POST", "/api/v1/prioritize", json.dumps({"tenantId": tid, "items": items}), jh(key))
        if s != 200:
            return f"HTTP {s}"
        ids = [i["workItem"]["id"] for i in json.loads(text)["items"]]
        return None if all(x.startswith(f"T{j}_") for x in ids) and len(ids) == 20 else f"tenant {j} got foreign or missing items"
    with ThreadPoolExecutor(max_workers=16) as ex:
        problems = [p for p in ex.map(iso, [(j, r) for j in range(4) for r in range(15)]) if p]
    rep.check("every response contained only its own tenant's items", not problems, "; ".join(problems[:3]))

    print("\n[4] Concurrent reviews for ONE tenant (checks for lost updates and crashes)")
    batches = []
    for i in range(12):
        s, r = prioritize(api, t, k, payload(gen_batch(random.Random(500 + i), 8, today, prefix=f"c{i}_")))
        batches.append(r)
    def review(r):
        dec = [{"workItemId": i["workItem"]["id"], "managerRank": 9 - i["result"]["rank"], "reviewStatus": "OVERRIDDEN"} for i in r["items"]]
        return raw(base, "POST", "/api/v1/review", json.dumps({"tenantId": t, "batchId": r["batchId"], "decisions": dec}), jh(k))[0]
    with ThreadPoolExecutor(max_workers=12) as ex:
        codes = list(ex.map(review, batches))
    rep.check("all 12 simultaneous reviews succeeded", all(c == 200 for c in codes), f"status codes: {codes}")
    s, r = prioritize(api, t, k, payload(gen_batch(rnd, 10, today)))
    sc = [i["result"]["score"] for i in r["items"]] if s == 200 else []
    rep.check("scores still finite and bounded after concurrent learning", s == 200 and all(math.isfinite(x) and 0 <= x <= 100.01 for x in sc))
    rep.note("lost-update check needs the database",
             "if learned_weights.feedback_count is not 12 batches x 8 items above this run's starting value, concurrent reviews overwrote each other")
    return rep.summary()


# ----------------------------------------------------------------------------- 4) inference on real data
def spearman(xs, ys):
    def ranks(v):
        order = sorted(range(len(v)), key=lambda i: v[i])
        r = [0.0] * len(v)
        i = 0
        while i < len(order):
            j = i
            while j + 1 < len(order) and v[order[j + 1]] == v[order[i]]:
                j += 1
            for q in range(i, j + 1):
                r[order[q]] = (i + j) / 2 + 1
            i = j + 1
        return r
    rx, ry = ranks(xs), ranks(ys)
    mx, my = mean(rx), mean(ry)
    num = sum((a - mx) * (b - my) for a, b in zip(rx, ry))
    den = math.sqrt(sum((a - mx) ** 2 for a in rx) * sum((b - my) ** 2 for b in ry))
    return num / den if den else float("nan")


def auc(scores, positive):
    pos = [s for s, p in zip(scores, positive) if p]
    neg = [s for s, p in zip(scores, positive) if not p]
    if not pos or not neg:
        return float("nan")
    wins = sum((1.0 if a > b else 0.5 if a == b else 0.0) for a in pos for b in neg)
    return wins / (len(pos) * len(neg))


def clean(text):
    return re.sub(r"\s+", " ", re.sub(r"<[^>]+>|\{html\}|\{code[^}]*\}", " ", text or "")).strip()


def run_inference(api, secret, a):
    rep = Report()
    csv.field_size_limit(sys.maxsize)
    rows = []
    with open(a.csv, newline="", encoding="utf-8", errors="replace") as f:
        for row in csv.DictReader(f):
            if a.project and a.project_col in row and row[a.project_col] != a.project:
                continue
            if row.get(a.target_col, "").strip() == "":
                continue
            rows.append(row)
    order = [x.strip().lower() for x in a.priority_order.split(",")]
    sample = []
    for row in rows:
        if a.target_type == "storypoints":
            try:
                sample.append((row, float(row[a.target_col])))
            except ValueError:
                pass
        elif row[a.target_col].strip().lower() in order:
            sample.append((row, order.index(row[a.target_col].strip().lower()) + 1))
    random.Random(a.seed).shuffle(sample)
    sample = sample[:a.limit]
    if len(sample) < 30:
        sys.exit(f"only {len(sample)} usable rows found - check --csv, --target-col and --project")
    print(f"Using {len(sample)} real issues from {a.csv}" + (f" (project {a.project})" if a.project else ""))

    t, k = create_tenant(api, secret, "extra-inference")
    inferred = []
    for i in range(0, len(sample), a.batch_size):
        chunk = sample[i:i + a.batch_size]
        items = [make_item(f"i{i + j}", title=clean(r[a.title_col])[:300], desc=clean(r.get(a.desc_col, ""))[:3000])
                 for j, (r, _) in enumerate(chunk)]
        s, resp = prioritize(api, t, k, items)
        if s != 200:
            sys.exit(f"prioritize failed (HTTP {s}): {str(resp)[:200]}")
        m = by_id(resp)
        for j in range(len(chunk)):
            w = m[f"i{i + j}"]["workItem"]
            inferred.append((w["effortEstimate"]["value"], w["businessValue"]["value"], w["businessValue"]["status"]))

    truth = [y for _, y in sample]
    if a.target_type == "storypoints":
        eff = [float(e) for e, _, _ in inferred]
        cap = [min(y, 13.0) for y in truth]
        med = statistics.median(cap)
        mae_e = mean(abs(c - e) for c, e in zip(cap, eff))
        mae_b = mean(abs(c - med) for c in cap)
        within = 100 * sum(1 for c, e in zip(cap, eff) if abs(c - e) <= 2) / len(cap)
        rho = spearman(eff, truth)
        print("\nEffort inference versus real story points")
        print(f"  Spearman correlation (inferred vs real):      {rho:+.3f}   (0 = no relationship)")
        print(f"  Mean absolute error, engine:                  {mae_e:.2f} points")
        print(f"  Mean absolute error, 'always guess {med:g}':       {mae_b:.2f} points   <- the baseline to beat")
        print(f"  Within +/-2 points of the real value:         {within:.0f}%")
        print(f"  distinct values the engine produced:          {len(set(round(e, 1) for e in eff))}")
        rep.note("how to read this", "if the engine's error is not clearly below the always-guess-median baseline, the effort heuristic "
                 "adds nothing and should be replaced or removed. For scale, trained text models reported in the research literature "
                 "reach roughly 2.4-2.6 points of error on this kind of data.")
        rep.check("effort guesses beat the median baseline", mae_e < mae_b, f"engine {mae_e:.2f} vs baseline {mae_b:.2f}")
    else:
        bv = [float(b) for _, b, _ in inferred]
        fired = [(b, y) for (_, b, st), y in zip(inferred, truth) if st == "INFERRED" and b != 5]
        print("\nBusiness-value inference versus real priority labels")
        print(f"  keyword rule fired (value not the neutral 5):  {100 * len(fired) / len(truth):.0f}% of issues")
        print(f"  Spearman correlation (inferred vs priority):   {spearman(bv, truth):+.3f}")
        top = max(truth) - 1 if max(truth) > 2 else max(truth)
        print(f"  AUC for 'high priority' (>= level {top}):           {auc(bv, [y >= top for y in truth]):.3f}   (0.5 = random, 1.0 = perfect)")
        for val in (8, 5, 3):
            ys = [y for b, y in zip(bv, truth) if b == val]
            if ys:
                print(f"  mean human priority level where engine inferred {val}: {mean(ys):.2f}  (n={len(ys)}, scale 1-{len(order)})")
        rep.note("how to read this", "if most issues get the neutral 5 and AUC is close to 0.5, keyword inference is not predicting "
                 "real priority; treat inferred business value as a placeholder the manager must review, not an estimate.")
    return rep.summary()


# ----------------------------------------------------------------------------- main
def main():
    p = argparse.ArgumentParser(description="Waypoint pre-integration tests")
    p.add_argument("command", choices=["properties", "robustness", "load", "inference"])
    p.add_argument("--base", default="http://localhost:8080")
    p.add_argument("--admin-secret", required=True)
    p.add_argument("--seed", type=int, default=42)
    p.add_argument("--trials", type=int, default=60, help="properties: random trials per test")
    p.add_argument("--big-upload-mb", type=int, default=12, help="robustness: oversize upload test")
    p.add_argument("--sizes", default="10,50,200,1000,3000", help="load: batch sizes")
    p.add_argument("--threads", type=int, default=20, help="load: concurrent clients")
    p.add_argument("--csv", help="inference: CSV of real issues")
    p.add_argument("--title-col", default="title")
    p.add_argument("--desc-col", default="description")
    p.add_argument("--target-col", default="storypoint")
    p.add_argument("--target-type", choices=["storypoints", "priority"], default="storypoints")
    p.add_argument("--project-col", default="project")
    p.add_argument("--project", default=None, help="only rows whose project column equals this")
    p.add_argument("--priority-order", default="trivial,minor,major,critical,blocker", help="lowest to highest")
    p.add_argument("--limit", type=int, default=400)
    p.add_argument("--batch-size", type=int, default=50)
    a = p.parse_args()
    api = Api(a.base)
    if a.command == "properties":
        sys.exit(run_properties(api, a.admin_secret, a.trials, a.seed))
    if a.command == "robustness":
        sys.exit(run_robustness(api, a.admin_secret, a.big_upload_mb))
    if a.command == "load":
        sys.exit(run_load(api, a.admin_secret, [int(x) for x in a.sizes.split(",")], a.threads, a.seed))
    if not a.csv:
        sys.exit("inference needs --csv")
    sys.exit(run_inference(api, a.admin_secret, a))


if __name__ == "__main__":
    main()
