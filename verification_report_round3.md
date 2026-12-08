# Waypoint Verification Report — Round 3

Generated: 2026-12-02 (Windows / PowerShell, working directory `D:\FYP 2`).
No git tags were created. `data/` and `knowledge-attachments/` were left untouched. No real API keys were committed.

---

## Task 1: Line Endings Audit & Cleanup

### Configuration & File Diff Checks
- `git config core.autocrlf`: `true`
- `.gitattributes` exists (`Test-Path .gitattributes`): `False`
- `git diff --ignore-cr-at-eol --stat` and `git diff --stat`: Both showed **only the 4 real files**:
  - `src/main/java/com/waypoint/api/PrioritizationService.java` (`4 -`)
  - `src/main/java/com/waypoint/feedback/FeedbackLearningService.java` (`17 -`)
  - `src/test/java/com/waypoint/FeedbackLearningTests.java` (`94 +-`)
  - `waypoint_blackbox.py` (`8 +-`)
  - Zero line-ending-only modified files existed (`0` extra files to restore with `git checkout -- <file>`).

### Line-Ending Style (`HEAD` vs. Working Copy Before & After)
All 4 files use pure `LF` in `HEAD`. `FeedbackLearningService.java` had `CRLF` in the working copy and was converted to `LF`; the other 3 files were already pure `LF`:

| File | `HEAD` | Working Copy (Before) | Action | Working Copy (After) |
|---|---|---|---|---|
| `src/main/java/com/waypoint/api/PrioritizationService.java` | `LF (204)` | `LF (200)` | Kept `LF` | `LF=200, CRLF=0` |
| `src/main/java/com/waypoint/feedback/FeedbackLearningService.java` | `LF (100)` | `CRLF (83)` | Converted to `LF` | `LF=83, CRLF=0` |
| `src/test/java/com/waypoint/FeedbackLearningTests.java` | `LF (321)` | `LF (345)` | Kept `LF` | `LF=345, CRLF=0` |
| `waypoint_blackbox.py` | `LF (354)` | `LF (354)` | Kept `LF` | `LF=354, CRLF=0` |

### `git status --short` (Pre-Commit, After Line-Ending Fix)
```text
 M src/main/java/com/waypoint/api/PrioritizationService.java
 M src/main/java/com/waypoint/feedback/FeedbackLearningService.java
 M src/test/java/com/waypoint/FeedbackLearningTests.java
 M waypoint_blackbox.py
?? blackbox_lr001.txt
?? blackbox_lr001_curves.csv
?? blackbox_lr001_plot.png
?? blackbox_lr001_summary.csv
?? blackbox_lr002.txt
?? blackbox_lr002_curves.csv
?? blackbox_lr002_live.txt
?? blackbox_lr002_live_curves.csv
?? blackbox_lr002_live_plot.png
?? blackbox_lr002_live_summary.csv
?? blackbox_lr002_plot.png
?? blackbox_lr002_summary.csv
?? multirun_live.txt
?? multirun_live_curves.csv
?? multirun_live_plot.png
?? multirun_live_summary.csv
?? verification_report.md
?? verification_report_round2.md
```

---

## Task 2: Build and Full Test Run

### 1. Bare `mvn -q clean test`
```powershell
mvn -q clean test
```
Output summary (exited with code `1`):
```text
[ERROR] Failed to execute goal org.apache.maven.plugins:maven-clean-plugin:3.3.2:clean (default-clean) on project waypoint: Failed to delete D:\FYP 2\target\test-classes -> [Help 1]
```
Reason: On Windows, the host IDE/Java Language Server kept an active folder handle on `D:\FYP 2\target\test-classes` (preventing `rmdir` on the already-emptied directory).

### 2. Clean Compile & Test Run (`-Dmaven.clean.failOnError=false`)
```powershell
mvn "-Dmaven.clean.failOnError=false" clean test
```
Cleaned all `.class` files, recompiled `55` main source files and `6` test source files via `javac` (`release 17`), and ran Surefire cleanly (exited `0`):

```text
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.940 s -- in com.waypoint.ConnectorContractTests
[INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 10.04 s -- in com.waypoint.FeedbackLearningTests
[INFO] Tests run: 14, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.038 s -- in com.waypoint.InferenceTests
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.232 s -- in com.waypoint.KnowledgeSearchTests
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.036 s -- in com.waypoint.PriorityControllerValidationTests
[INFO] Tests run: 15, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.034 s -- in com.waypoint.ScoringEngineTests
[INFO] 
[INFO] Results:
[INFO] 
[INFO] Tests run: 58, Failures: 0, Errors: 0, Skipped: 0
[INFO] 
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```

| Test Class | Tests Run | Passed | Failed | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `ConnectorContractTests` | 2 | 2 | 0 | 0 | 0 |
| `FeedbackLearningTests` | 13 | 13 | 0 | 0 | 0 |
| `InferenceTests` | 14 | 14 | 0 | 0 | 0 |
| `KnowledgeSearchTests` | 12 | 12 | 0 | 0 | 0 |
| `PriorityControllerValidationTests` | 2 | 2 | 0 | 0 | 0 |
| `ScoringEngineTests` | 15 | 15 | 0 | 0 | 0 |
| **Total** | **58** | **58** | **0** | **0** | **0** |

---

## Task 3: JAR Packaging & Live Evaluation Checks

### Commands Executed
```powershell
mvn -q package -DskipTests
$env:ADMIN_BOOTSTRAP_SECRET="HAMMAD"; java -jar target/waypoint-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo --server.port=8080
py -3.14 waypoint_eval.py checks --admin-secret HAMMAD
```
- Packaging exited `0`.
- Server started (`Started WaypointApplication in 11.812 seconds`).
- Evaluation harness output summary:
```text
==== 31/31 checks passed ====
```
- Server stopped cleanly after checks completed.

---

## Task 4: Commit (Untagged)

### Commands Executed
```powershell
git add -- src/main/java/com/waypoint/api/PrioritizationService.java src/main/java/com/waypoint/feedback/FeedbackLearningService.java src/test/java/com/waypoint/FeedbackLearningTests.java waypoint_blackbox.py
git diff --cached --stat
git commit -m "Remove unused learning-rate helpers; align offline replica to lr=0.02"
git log --oneline -3
```

### Exact Output Summary
- Staged & committed: `4 files changed, 63 insertions(+), 60 deletions(-)` (`PrioritizationService.java`, `FeedbackLearningService.java`, `FeedbackLearningTests.java`, `waypoint_blackbox.py`).
- New commit hash: **`4f92bfd`** (`Remove unused learning-rate helpers; align offline replica to lr=0.02`).
- `git log --oneline -3`:
```text
4f92bfd Remove unused learning-rate helpers; align offline replica to lr=0.02
89a826a feat: add core prioritization services, PMO connectors, and knowledge base features
fd40356 No changes provided
```
- No git tag was created; commit was not pushed to `origin/main`.

---

## Items Not Run in Round 3
1. **Docker / PostgreSQL (`postgres` profile):** Not run (Docker and local PostgreSQL unavailable).
2. **Live OpenProject & Taiga servers:** Not run (covered offline via `ConnectorContractTests`).
3. **`waypoint_eval_extra.py` suites (`properties`, `robustness`, `load`, `inference`):** Not run in Round 3.
4. **Cross-restart database persistence:** Not run in Round 3.
5. **Human ranking evaluation study:** Not run (requires human participants).
