# Waypoint Verification Report

Generated: 2026-12-02 (Windows / PowerShell, working directory `D:\FYP 2`).
No git tags were created and no files inside `data/` or `knowledge-attachments/` were modified.

---

## Task A: Confirm the Learning Rule & Caller Audit

### Files Checked
- `src/main/java/com/waypoint/feedback/FeedbackLearningService.java`
- `src/main/java/com/waypoint/api/PrioritizationService.java`
- `src/main/java/com/waypoint/api/PriorityController.java`
- `src/test/java/com/waypoint/FeedbackLearningTests.java`

### Exact Search Command & Findings
```powershell
git grep -n -E "learnReviewBatch|applyPairwiseAdjustment|updateVector|learnFromFeedback|applyFeedbackCount|reviewBatch" -- .
```

1. **`FeedbackLearningService.learnFromFeedback` (`FeedbackLearningService.java`, lines 8–48, 86–98):**
   - Confirmed step size is `double lr = 0.02;` (line 17).
   - Iterates over unordered pairs `(i, j)` with `j = i + 1` where `managerRank` and `score` are non-null, updating only on mis-ordered pairs (`r1.getManagerRank() < r2.getManagerRank() && r1.getScore() < r2.getScore()`, or the symmetric inverse).
   - Updates `weights[k] += lr * (prefFeats[k] - disprefFeats[k])` (line 41) and immediately clips each element with `weights[k] = Math.max(0.01, weights[k])` (line 42) inside the pair update loop.
   - Calls `normalizeWeights(weights, currentWeights)` (line 47, implemented at lines 86–98), which clips each weight at `0.01` and divides by the total sum so the 5 weights sum to `1.0`.

2. **`PrioritizationService` review entrypoint (naming discrepancy vs. prompt):**
   - `PrioritizationService.reviewBatch` **does not exist** (`git grep` returned 0 matches for `reviewBatch` repository-wide).
   - `PriorityController.review` (`PriorityController.java`, line 142) calls **`PrioritizationService.processReview(Long tenantId, String batchId, List<ReviewRequest.Decision> decisions)`** (`PrioritizationService.java`, line 136).
   - Inside `processReview`, inside a per-tenant synchronized transaction (`PrioritizationService.java`, lines 160–164), it calls:
     1. `feedbackLearningService.learnFromFeedback(records, weights);` (line 161, once per review)
     2. `feedbackLearningService.applyFeedbackCount(weights, decisions.size());` (line 162, immediately after)
   - `PrioritizationService.learnReviewBatch(List<FeedbackRecord> records, LearnedWeights weights)` (`PrioritizationService.java`, lines 175–177) has **zero callers anywhere** in `src/main` or `src/test`.

3. **Callers of `applyPairwiseAdjustment` and `updateVector`:**
   - **Production code (`src/main`):** 0 callers for either method.
   - **Test code (`src/test/java/com/waypoint/FeedbackLearningTests.java`):** **active callers exist for both methods:**
     - `applyPairwiseAdjustment` (uses step `0.01`, line 54 of `FeedbackLearningService.java`):
       - `FeedbackLearningTests.java:103` (`pairwiseAdjustmentLearningRateIsExactly0Point01`)
       - `FeedbackLearningTests.java:120` (`weightsAreClippedToMinimum0Point01`)
       - `FeedbackLearningTests.java:220` (`learnedWeightsNormalizeToExactUnity`)
     - `updateVector` (uses step `0.01`, line 68 of `FeedbackLearningService.java`):
       - `FeedbackLearningTests.java:229` (`pairwiseComparisonHandlesHigherFeatureScoreDifference`)

---

## Task B: Align Offline Script with the App (`lr = 0.02`) & Compare Curves

### Files Checked & Edited
- **Edited `waypoint_blackbox.py`:**
  - Changed `--wp-lr` default from `0.01` to `0.02` (`waypoint_blackbox.py`, line 231), keeping `--wp-lr` configurable.
  - Updated the module docstring (line 17) and `WaypointLearner` docstring (line 111) from `0.01` to `0.02` for the learning rate, while leaving the weight floor clip `np.maximum(0.01, ...)` on line 126 unchanged (matching Java's `Math.max(0.01, weights[k])`).
- **Checked `waypoint_multirun.py`:**
  - Inspected all lines (`1–230`) and ran `Select-String` for `0.01|0.02|lr|wp_lr|wp-lr`: **no learning-rate parameter exists** in `waypoint_multirun.py` because it evaluates the live Java HTTP server (`/api/v1/prioritize` and `/api/v1/review`), where `FeedbackLearningService` sets `lr = 0.02`. Left `waypoint_multirun.py` unchanged.

### Commands Executed
Note: Default `python` on this system (`Python 3.15`) lacked `numpy` and `scikit-learn`, so both benchmark runs used `py -3.14` (`Python 3.14` with `numpy 2.5.5`, `scikit-learn 1.9.1`, `matplotlib 3.11.2`). Both runs saved outputs to separate prefixes (`blackbox_lr002_*` and `blackbox_lr001_*`) without modifying the existing `blackbox_summary.csv` / `blackbox_curves.csv` / `blackbox_plot.png`. Both passed `--waypoint-curves multirun_curves.csv` (read-only) to compare directly against the recorded Java app curves in the repository.

```powershell
py -3.14 waypoint_blackbox.py --wp-lr 0.02 --waypoint-curves multirun_curves.csv --out-prefix blackbox_lr002 | Tee-Object -FilePath blackbox_lr002.txt
py -3.14 -u waypoint_blackbox.py --wp-lr 0.01 --waypoint-curves multirun_curves.csv --out-prefix blackbox_lr001 | Tee-Object -FilePath blackbox_lr001.txt
```

Generated separate output files:
- `0.02`: `blackbox_lr002_summary.csv`, `blackbox_lr002_curves.csv`, `blackbox_lr002_plot.png`, `blackbox_lr002.txt`
- `0.01`: `blackbox_lr001_summary.csv`, `blackbox_lr001_curves.csv`, `blackbox_lr001_plot.png`, `blackbox_lr001.txt`

### Tau Values for "Waypoint rule" vs. Existing Repository CSVs (`blackbox_summary.csv` & `multirun_summary.csv`)

Note: No file named `handoff_report.md` exists in `D:\FYP 2`; the repo's pre-existing summary figures live in `blackbox_summary.csv` (previously generated at `lr = 0.01`) and `multirun_summary.csv` / `multirun_curves.csv` (previously recorded live Java app curves from commit `d40a2f7`).

| Config | Metric Window | Existing `blackbox_summary.csv` (`0.01`) | Fresh `--wp-lr 0.01` (`blackbox_lr001_summary.csv`) | Fresh `--wp-lr 0.02` (`blackbox_lr002_summary.csv`) | Recorded Java App `multirun_summary.csv` |
|---|---|---:|---:|---:|---:|
| `linear, noise 0.0` | rounds 1–10 | `0.7714` | `0.7714` | `0.8136` | `+0.826` (`first10`) |
| `linear, noise 0.0` | rounds 11–30 | `0.9304` | `0.9304` | `0.9679` | — |
| `linear, noise 0.0` | rounds 31–60 | `0.9807` | `0.9807` | `0.9805` | — |
| `linear, noise 0.0` | last 10 (mean +/- sd) | `0.9893 +/- 0.0061` | `0.9893 +/- 0.0061` | `0.9786 +/- 0.0130` | `+0.978 +/- 0.019` |
| `linear, noise 0.1` | rounds 1–10 | `0.5900` | `0.5900` | `0.6093` | `+0.610` (`first10`) |
| `linear, noise 0.1` | rounds 11–30 | `0.6814` | `0.6814` | `0.6700` | — |
| `linear, noise 0.1` | rounds 31–60 | `0.6879` | `0.6879` | `0.6838` | — |
| `linear, noise 0.1` | last 10 (mean +/- sd) | `0.7064 +/- 0.0723` | `0.7064 +/- 0.0723` | `0.7036 +/- 0.0640` | `+0.691 +/- 0.076` |
| `nonlinear, noise 0.0` | rounds 1–10 | `0.5943` | `0.5943` | `0.6143` | `+0.623` (`first10`) |
| `nonlinear, noise 0.0` | rounds 11–30 | `0.6875` | `0.6875` | `0.7046` | — |
| `nonlinear, noise 0.0` | rounds 31–60 | `0.6955` | `0.6955` | `0.6893` | — |
| `nonlinear, noise 0.0` | last 10 (mean +/- sd) | `0.7057 +/- 0.0640` | `0.7057 +/- 0.0640` | `0.6921 +/- 0.0746` | `+0.688 +/- 0.076` |
| `nonlinear, noise 0.1` | rounds 1–10 | `0.5029` | `0.5029` | `0.5136` | `+0.516` (`first10`) |
| `nonlinear, noise 0.1` | rounds 11–30 | `0.5854` | `0.5854` | `0.5882` | — |
| `nonlinear, noise 0.1` | rounds 31–60 | `0.5712` | `0.5712` | `0.5669` | — |
| `nonlinear, noise 0.1` | last 10 (mean +/- sd) | `0.5664 +/- 0.0797` | `0.5664 +/- 0.0797` | `0.5543 +/- 0.0779` | `+0.551 +/- 0.087` |

### Curve Gap vs. Recorded App Learning Curves (`multirun_curves.csv`)

The app's previously recorded learning curves are present in `multirun_curves.csv` (from commit `d40a2f7`; note that `waypoint_multirun.py` itself was **not** re-run live in this verification session). Comparing both offline runs directly against `multirun_curves.csv`:

| Config | Mean `|offline fixed - app control|` | Mean `|offline waypoint - app learner|` (`lr=0.01`) | Mean `|offline waypoint - app learner|` (`lr=0.02`) |
|---|---:|---:|---:|
| `linear, noise 0.0` | `0.000` | `0.028` | `0.010` |
| `linear, noise 0.1` | `0.000` | `0.018` | `0.013` |
| `nonlinear, noise 0.0` | `0.000` | `0.024` | `0.014` |
| `nonlinear, noise 0.1` | `0.000` | `0.021` | `0.014` |

- **Does `0.02` close the gap?** **Mostly yes, substantially** — across all four configs, switching `--wp-lr` from `0.01` to `0.02` reduced mean absolute curve distance from `0.018–0.028` down to `0.010–0.014` (e.g., from `0.028` to `0.010` on `linear, noise 0.0`, where early rounds 1–10 moved from `0.7714` to `0.8136` vs. app `+0.826`, and last-10 tau changed from `0.9893` to `0.9786` vs. app `+0.978`).
- **Why a small `0.010–0.014` difference remains:** Inspected code shows two remaining structural differences between `WaypointLearner.update` (`waypoint_blackbox.py`) and the Java backend:
  1. Before activation (`count < 20`, rounds 1–3), `WaypointLearner.update` checks pair mis-ordering using `self.w` (the updated weights, line 124), whereas Java's `PriorityController` scores pre-activation batches with `RuleBasedPriorityScorer` (`DEFAULT_W`, lines 60–64) and stores that rule score in `FeedbackRecord.score`, which `learnFromFeedback` compares during updates.
  2. `WaypointLearner.update` iterates `(i, j)` sorted by preferred index `i` across `(0..n-1) x (0..n-1)`, whereas `learnFromFeedback` iterates unordered `i < j` in batch order.

---

## Task C: Dead Code Cleanup Decision

- **Action taken:** **None — left `applyPairwiseAdjustment` and `updateVector` intact.**
- **Reason:** Task A confirmed active callers in `src/test/java/com/waypoint/FeedbackLearningTests.java` (lines `103`, `120`, `220`, and `229`). Removing them without also changing/removing tests would break test compilation (`mvn test`) and violate Task C's explicit condition ("including in tests... If any caller exists, leave them and report it"). Note that `FeedbackLearningTests` tests `0.01` explicitly against `applyPairwiseAdjustment` (line 90) and `updateVector` (line 232), while testing `0.02` against `learnFromFeedback` (line 57) — those legacy helper methods and tests are out of sync with the `0.02` production path, and `PrioritizationService.learnReviewBatch` (lines 175–177) has zero callers anywhere. Both were left untouched per ground rules.

---

## Task D: Test & Live Evaluation Check Results

### 1. Maven Test Suite
Command executed:
```powershell
mvn test
```

Exact output summary lines:
```text
[INFO] -------------------------------------------------------
[INFO]  T E S T S
[INFO] -------------------------------------------------------
[INFO] Running com.waypoint.ConnectorContractTests
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.220 s -- in com.waypoint.ConnectorContractTests
[INFO] Running com.waypoint.FeedbackLearningTests
[INFO] Tests run: 14, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 12.52 s -- in com.waypoint.FeedbackLearningTests
[INFO] Running com.waypoint.InferenceTests
[INFO] Tests run: 14, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.054 s -- in com.waypoint.InferenceTests
[INFO] Running com.waypoint.KnowledgeSearchTests
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.294 s -- in com.waypoint.KnowledgeSearchTests
[INFO] Running com.waypoint.PriorityControllerValidationTests
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.047 s -- in com.waypoint.PriorityControllerValidationTests
[INFO] Running com.waypoint.ScoringEngineTests
[INFO] Tests run: 15, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.048 s -- in com.waypoint.ScoringEngineTests
[INFO] 
[INFO] Results:
[INFO] 
[INFO] Tests run: 59, Failures: 0, Errors: 0, Skipped: 0
[INFO] 
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```
Exact counts: **59 run, 59 passed, 0 failed, 0 skipped**.

### 2. Evaluation Harness Checks
Server command (started with `ADMIN_BOOTSTRAP_SECRET="HAMMAD"`, `demo` profile, port `8080`):
```powershell
$env:ADMIN_BOOTSTRAP_SECRET="HAMMAD"; java -jar target/waypoint-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo --server.port=8080 --waypoint.admin.bootstrap-secret=HAMMAD
```
Check command executed:
```powershell
python waypoint_eval.py checks --admin-secret HAMMAD
```
Exact output summary line:
```text
==== 31/31 checks passed ====
```
Exact counts: **31 passed, 0 failed**.

---

## Differences vs. Pre-Existing / Handoff Figures

1. **Method name & location:** `PrioritizationService.reviewBatch` does not exist; the live review handler called by `PriorityController.review` is `PrioritizationService.processReview` (lines 136–167).
2. **`applyPairwiseAdjustment` & `updateVector`:** Have 0 production callers, **but 4 test call sites** (`FeedbackLearningTests.java` lines 103, 120, 220, 229), so they are not dead relative to the test suite. They still hardcode `0.01`, whereas active learning (`learnFromFeedback`) uses `0.02`.
3. **Offline learning script (`waypoint_blackbox.py`) vs. recorded figures (`blackbox_summary.csv`):**
   - Re-running at `--wp-lr 0.01` reproduced `blackbox_summary.csv` identically to 4 decimal places.
   - Aligning to `--wp-lr 0.02` moved rounds 1–10 on `linear, noise 0.0` from `0.7714` to `0.8136` (and last-10 tau from `0.9893` to `0.9786`), cutting the mean absolute curve gap against `multirun_curves.csv` from `0.028` to `0.010` (`linear, noise 0.0`), `0.018` to `0.013` (`linear, noise 0.1`), `0.024` to `0.014` (`nonlinear, noise 0.0`), and `0.021` to `0.014` (`nonlinear, noise 0.1`).
   - `waypoint_multirun.py` had no `0.01` setting to update; it evaluates the backend over HTTP.
4. **Java & harness test counts:** Both `mvn test` (`59/59`, 0 failures, 0 skipped) and `waypoint_eval.py checks` (`31/31`) matched freshly on re-run.

---

## Items Not Run in This Verification Session

1. **Docker & Live PostgreSQL (`postgres` profile):** Not run (`docker` / local PostgreSQL server unavailable in this environment).
2. **Live OpenProject and Taiga instances:** Not run (no live OpenProject or Taiga servers configured locally; connector HTTP mapping is verified via offline `MockRestServiceServer` fixture tests in `ConnectorContractTests`).
3. **Fresh live multi-seed run (`waypoint_multirun.py`):** Not re-run live in this session; curve comparisons above used the existing `multirun_curves.csv` / `multirun_summary.csv` recorded in the repository (`d40a2f7`).
4. **`waypoint_eval_extra.py` suites (`properties`, `robustness`, `load`, `inference`):** Not re-run during this specific verification pass.
5. **Cross-restart persistent H2/Postgres check:** Not re-run during this specific verification pass (covered previously, not executed after this session's `waypoint_blackbox.py` edit).
6. **Human evaluation ranking study:** Cannot be automated; requires human participants.
