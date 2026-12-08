# Waypoint Verification Report — Round 2

Generated: 2026-12-02 (Windows / PowerShell, working directory `D:\FYP 2`).
No git commit or git tag was created. `data/`, `knowledge-attachments/`, `verification_report.md`, `multirun_summary.csv`, and `multirun_curves.csv` were not modified.

---

## Task 1: Git State & Live `waypoint_multirun.py` Against Current Build

### Initial Git State & Uncommitted Changes
- **Git `HEAD` (`main`, synced with `origin/main`):** `89a826a` (`feat: add core prioritization services, PMO connectors, and knowledge base features`)
- **Recent commits (`git log --oneline -5`):**
  - `89a826a` — `feat: add core prioritization services, PMO connectors, and knowledge base features`
  - `fd40356` — `No changes provided`
  - `653353a` — `style: format FeedbackLearningTests.java`
  - `1e453d6` — `feat(eval): add offline blackbox benchmark comparing fixed, waypoint, logreg, and gbm`
  - `d40a2f7` — `feat(core): clean multi-tenant auth, 51 comprehensive mutation unit tests, and verified feedback loop`
- **Uncommitted changes present at start of Round 2:**
  - Modified: `waypoint_blackbox.py` (`--wp-lr` default and docstrings updated from `0.01` to `0.02`; weight floor `0.01` kept unchanged).
  - Unchanged vs `HEAD`: `FeedbackLearningService.java` (0 uncommitted changes at start).
  - Untracked: `blackbox_lr001*`, `blackbox_lr002*`, `verification_report.md`.

### Commands Executed (Build, Server, and Live Multirun)
```powershell
mvn -q package -DskipTests
$env:ADMIN_BOOTSTRAP_SECRET="HAMMAD"; java -jar target/waypoint-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo --server.port=8080 --waypoint.admin.bootstrap-secret=HAMMAD
py -3.14 -u waypoint_multirun.py --base http://localhost:8080 --admin-secret HAMMAD --seeds 10 --rounds 60 --batch-size 8 --configs linear:0,linear:0.1,nonlinear:0,nonlinear:0.1 --manager-weights 0.15,0.50,0.20,0.10,0.05 --out-prefix multirun_live | Tee-Object -FilePath multirun_live.txt
```
(`mvn -q package -DskipTests` exited `0`; `WaypointApplication` started in `12.194s`; `waypoint_multirun.py` completed in `104s` and wrote `multirun_live_summary.csv`, `multirun_live_curves.csv`, `multirun_live_plot.png`, `multirun_live.txt`.)

### Exact Output Summary (`multirun_live_summary.csv`)
| Config | Learner first 10 | Learner last 10 (mean +/- sd) | Control first 10 | Control last 10 (mean +/- sd) | Paired diff [95% CI] | Seeds learner wins | Sign-test p | Median activation round |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `linear, noise 0.0` | `+0.826` | `+0.978 +/- 0.019` | `+0.684` | `+0.647 +/- 0.038` | `+0.331 [+0.302, +0.359]` | `10/10` | `0.0020` | `4` |
| `linear, noise 0.1` | `+0.610` | `+0.691 +/- 0.076` | `+0.546` | `+0.546 +/- 0.049` | `+0.145 [+0.089, +0.201]` | `10/10` | `0.0020` | `4` |
| `nonlinear, noise 0.0` | `+0.623` | `+0.688 +/- 0.076` | `+0.566` | `+0.519 +/- 0.077` | `+0.169 [+0.118, +0.221]` | `10/10` | `0.0020` | `4` |
| `nonlinear, noise 0.1` | `+0.516` | `+0.551 +/- 0.087` | `+0.486` | `+0.457 +/- 0.079` | `+0.094 [+0.041, +0.148]` | `9/10` | `0.0039` | `4` |

### Live-vs-Recorded Curve Comparison (`multirun_live_curves.csv` vs. `multirun_curves.csv`)
```text
linear, noise 0.0      mean|live_learner - old_learner|=0.000000 (max=0.000000)   mean|live_control - old_control|=0.000000
linear, noise 0.1      mean|live_learner - old_learner|=0.000000 (max=0.000000)   mean|live_control - old_control|=0.000000
nonlinear, noise 0.0   mean|live_learner - old_learner|=0.000000 (max=0.000000)   mean|live_control - old_control|=0.000000
nonlinear, noise 0.1   mean|live_learner - old_learner|=0.000000 (max=0.000000)   mean|live_control - old_control|=0.000000
EXACT SUMMARY MATCH: True
```
- **Conclusion:** Yes — `multirun_curves.csv` and `multirun_summary.csv` remain **100% valid (`0.000000` difference)** for the current build.

---

## Task 2: Offline Gap Measured Against Live Curves

### Command Executed
```powershell
py -3.14 -u waypoint_blackbox.py --wp-lr 0.02 --waypoint-curves multirun_live_curves.csv --out-prefix blackbox_lr002_live | Tee-Object -FilePath blackbox_lr002_live.txt
```
(Completed in `566s`; saved `blackbox_lr002_live_summary.csv`, `blackbox_lr002_live_curves.csv`, `blackbox_lr002_live_plot.png`, `blackbox_lr002_live.txt`.)

### Exact Offline-vs-Live Results
| Config | Offline Waypoint rounds 1–10 | Offline Waypoint rounds 11–30 | Offline Waypoint rounds 31–60 | Offline Waypoint last 10 (mean +/- sd) | Mean `|offline fixed - app control|` | Mean `|offline waypoint - app learner|` | Old Report (`verification_report.md`) |
|---|---:|---:|---:|---:|---:|---:|---:|
| `linear, noise 0.0` | `0.8136` | `0.9679` | `0.9805` | `0.9786 +/- 0.0130` | `0.000` | **`0.010`** | `0.010` |
| `linear, noise 0.1` | `0.6093` | `0.6700` | `0.6838` | `0.7036 +/- 0.0640` | `0.000` | **`0.013`** | `0.013` |
| `nonlinear, noise 0.0` | `0.6143` | `0.7046` | `0.6893` | `0.6921 +/- 0.0746` | `0.000` | **`0.014`** | `0.014` |
| `nonlinear, noise 0.1` | `0.5136` | `0.5882` | `0.5669` | `0.5543 +/- 0.0779` | `0.000` | **`0.014`** | `0.014` |

- **Comparison with old report (`0.010–0.014`):** Identical across all four configurations (`0.010`, `0.013`, `0.014`, `0.014`) because `multirun_live_curves.csv` matches `multirun_curves.csv` with `0.000000` difference.

---

## Task 3: Dead Learning Code Removed, Replacement Tests & Re-Verification

### Deleted Production Methods
- **`PrioritizationService.learnReviewBatch`** (`src/main/java/com/waypoint/api/PrioritizationService.java`): Deleted (had 0 callers anywhere in `src/main` or `src/test`).
- **`FeedbackLearningService.applyPairwiseAdjustment`** and **`FeedbackLearningService.updateVector`** (`src/main/java/com/waypoint/feedback/FeedbackLearningService.java`): Deleted (had 0 callers in `src/main`; only called in `FeedbackLearningTests.java`).

Verified with:
```powershell
git grep -n -E "learnReviewBatch|applyPairwiseAdjustment|updateVector" -- .
```
(Returned 0 matches.)

### Deleted & Replacement Tests in `src/test/java/com/waypoint/FeedbackLearningTests.java`
Four tests calling the deleted methods were removed, and three replacement tests calling `learnFromFeedback` were added where behavior was not already covered (`14 - 4 + 3 = 13` tests in `FeedbackLearningTests`, lowering the project total from **59** to **58**):

1. **Deleted:** `pairwiseAdjustmentLearningRateIsExactly0Point01`
   - *What it checked:* Single-feature `[1,0,0,0,0]` vs `[0,0,0,0,0]` update step size (`0.01` on the legacy method) and normalization to `1.0`.
   - *Replacement:* None needed — `learningRateIsExactly0Point02InLearnFromFeedback` already verifies the exact step size (`lr = 0.02`, asserting `0.22 / 1.02` and `0.20 / 1.02`) and normalization on `learnFromFeedback`.
2. **Deleted:** `weightsAreClippedToMinimum0Point01`
   - *What it checked:* Negative weight updates starting from `0.01` are clipped at the `0.01` floor and weights still normalize to `1.0`.
   - *Replacement added:* **`learnFromFeedbackClipsWeightsToMinimum0Point01`** — passes a mis-ordered pair pushing `deadlineWeight` below `0.01` (`0.01 + 0.02 * (0.0 - 1.0) = -0.01`), verifying clipping (`0.01`) and `sum == 1.0`.
3. **Deleted:** `learnedWeightsNormalizeToExactUnity`
   - *What it checked:* Unnormalized starting weights `[0.80, 0.40, 0.40, 0.20, 0.20]` (sum `2.0`) normalize back to `1.0` even with equal features (`0.5`).
   - *Replacement added:* **`learnFromFeedbackNormalizesUnnormalizedWeightsToUnity`** — calls `learnFromFeedback` with sum `2.0` and identical `0.5` features on a mis-ordered pair, verifying `sum == 1.0` and `deadlineWeight == 0.40`.
4. **Deleted:** `pairwiseComparisonHandlesHigherFeatureScoreDifference`
   - *What it checked:* Multi-feature pairwise update deltas across all 5 dimensions (`[0.9, 0.8, 0.7, 0.6, 0.5]` vs `[0.1, 0.2, 0.3, 0.4, 0.5]`).
   - *Replacement added:* **`learnFromFeedbackAppliesMultiFeatureScoreDifferences`** — calls `learnFromFeedback` with `[0.9, 0.8, 0.7, 0.6, 0.5]` vs `[0.1, 0.2, 0.3, 0.4, 0.5]` from uniform `0.20` weights and verifies exact post-normalization weights (`0.216/1.040`, `0.212/1.040`, `0.208/1.040`, `0.204/1.040`, `0.200/1.040`) and `sum == 1.0`.

### Full Test Suite & Restarted Server Checks

**Maven test command & exact output summary:**
```powershell
mvn test
```
```text
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.597 s -- in com.waypoint.ConnectorContractTests
[INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 12.87 s -- in com.waypoint.FeedbackLearningTests
[INFO] Tests run: 14, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.069 s -- in com.waypoint.InferenceTests
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.264 s -- in com.waypoint.KnowledgeSearchTests
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.049 s -- in com.waypoint.PriorityControllerValidationTests
[INFO] Tests run: 15, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.043 s -- in com.waypoint.ScoringEngineTests
[INFO]
[INFO] Results:
[INFO]
[INFO] Tests run: 58, Failures: 0, Errors: 0, Skipped: 0
```
- **Test count explanation:** Reduced from `59` to **`58`** (`4` legacy tests deleted, `3` `learnFromFeedback` replacement tests added; the deleted `0.01` learning-rate test was already superseded by `learningRateIsExactly0Point02InLearnFromFeedback`). All `58/58` passed (`0` failures, `0` skipped).

**Restarted server + live harness checks:**
```powershell
mvn -q package -DskipTests
$env:ADMIN_BOOTSTRAP_SECRET="HAMMAD"; java -jar target/waypoint-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo --server.port=8080 --waypoint.admin.bootstrap-secret=HAMMAD
python waypoint_eval.py checks --admin-secret HAMMAD
```
(`WaypointApplication` started in `12.279s`.)
Exact output summary:
```text
==== 31/31 checks passed ====
```

---

## Task 4: Docstrings & Comments Check (`waypoint_blackbox.py`)
Verified via:
```powershell
Select-String -Path waypoint_blackbox.py -Pattern "0\.01"
```
Output shows only the `0.01` weight floor references remain (`line 17`: `weights clipped at 0.01`, `line 111`: `floor 0.01`, `line 126`: `np.maximum(0.01, ...)`). No docstrings or comments mentioning `0.01` as the learning rate remain.

---

## Modified & Untracked Files (`git status -s`)
- Modified (`git diff --stat`): `PrioritizationService.java`, `FeedbackLearningService.java`, `FeedbackLearningTests.java`, `waypoint_blackbox.py` (`4 files changed, 63 insertions(+), 60 deletions(-)`).
- Untracked outputs generated in verification: `multirun_live*`, `blackbox_lr002_live*`, `blackbox_lr001*`, `blackbox_lr002*`, `verification_report.md`, `verification_report_round2.md`.
- Nothing committed; no git tags created.

---

## Items Still Not Run in Round 2
1. **Docker / PostgreSQL (`postgres` profile):** Not run (Docker and local PostgreSQL unavailable).
2. **Real OpenProject & Taiga server instances:** Not run (covered offline only via `ConnectorContractTests`).
3. **`waypoint_eval_extra.py` suites (`properties`, `robustness`, `load`, `inference`):** Not re-run in Round 2.
4. **Cross-restart persistent database check (H2 file / Postgres):** Not re-run after Round 2 dead-code removal.
5. **Human ranking evaluation study:** Not run (manual external study).
