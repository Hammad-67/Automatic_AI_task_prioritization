# Waypoint Verification Report — Round 5 (Functional + Persistence Verification on Real Postgres)

Generated: 2026-12-09 (Windows / PowerShell, working directory `D:\FYP 2`, HEAD `4f92bfd`).
No production code, `ddl-auto` setting, schema, Flyway/Liquibase configuration, test files, `data/`, or `knowledge-attachments/` were changed. No real credentials were committed, and no git commit or git tag was created.

---

## Task 1: Functional Round-Trip on Real PostgreSQL 16.16

### Database & Server Setup
- Reset PostgreSQL cleanly against an empty database (`docker compose down -v` then `docker compose up -d postgres`), verified `PostgreSQL 16.16 (Debian 16.16-1.pgdg13+1) on x86_64-pc-linux-gnu, compiled by gcc (Debian 14.2.0-19) 14.2.0, 64-bit` and confirmed empty schema (`\dt` -> `Did not find any relations.`).
- Packaged `target/waypoint-0.0.1-SNAPSHOT.jar` (`mvn -q package -DskipTests`, exit `0`) and started it with `--spring.profiles.active=postgres`, `DATABASE_URL=jdbc:postgresql://localhost:5432/waypoint`, `DATABASE_USERNAME=waypoint`, `DATABASE_PASSWORD=waypoint`, and `ADMIN_BOOTSTRAP_SECRET=HAMMAD` (`Started WaypointApplication in 10.354 seconds`).

### Command & Exact Result
```powershell
py -3.14 waypoint_eval.py checks --base http://localhost:8080 --admin-secret HAMMAD
```
Exact summary output:
```text
==== 31/31 checks passed ====
```
- Authentication & tenant isolation (`6/6`), scoring math (`8/8`), deadline urgency (`3/3`), missing-field inference rules (`9/9`), and knowledge module isolation (`5/5`) all passed against real PostgreSQL (`31 passed, 0 failed`).

---

## Task 2: Restart Persistence on Real PostgreSQL (`fyp2-postgres-1`)

### Pre-Restart Setup
1. Created tenant `pg-persist-97371` (`tenantId=3`) via `POST /api/v1/admin/tenants`.
2. Prioritized and reviewed **3 batches of 8 items each** (`24` reviewed items > `20` activation threshold) via `POST /api/v1/prioritize` and `POST /api/v1/review` (reversing manager ranks so learned weights shift away from defaults).
3. Scored a 4th probe batch (`6` items, `pg-999-0`..`pg-999-5`) and verified `scoringMethod = "ml"`.
4. Created knowledge entry `id=2`, `title='PostgreSQL Persistent Runbook for Gateway Failover'` via `POST /api/v1/knowledge`.
5. Recorded PostgreSQL `learned_weights` (`::text` full precision via `psql`), stopped the Java process completely (leaving `fyp2-postgres-1` running), and started a fresh Java process on `--spring.profiles.active=postgres` (`Started WaypointApplication in 10.336 seconds`).

### Before vs. After Restart Comparison
| Metric | Pre-Restart (Process #1) | Post-Restart (Process #2) | Exact Match? |
|---|---:|---:|---|
| `tenant_id` | `3` | `3` | Yes |
| `feedback_count` | `24` | `24` | **Yes (`24 == 24`)** |
| `deadline_weight` | `0.42903756610726557` | `0.42903756610726557` | **Bit-for-bit identical** |
| `business_value_weight` | `0.19727743345681692` | `0.19727743345681692` | **Bit-for-bit identical** |
| `stakeholder_priority_weight` | `0.2976753759972222` | `0.2976753759972222` | **Bit-for-bit identical** |
| `dependency_pressure_weight` | `0.03179610527262253` | `0.03179610527262253` | **Bit-for-bit identical** |
| `effort_favorability_weight` | `0.044213519166072746` | `0.044213519166072746` | **Bit-for-bit identical** |
| `scoringMethod` (probe batch) | `ml` | `ml` | Yes |
| Probe batch scores (`6` items) | `92.64868839666077`, `37.810690361544836`, `56.751329416080246`, `71.67681399650266`, `25.059879603646245`, `62.322079179786805` | `92.64868839666077`, `37.810690361544836`, `56.751329416080246`, `71.67681399650266`, `25.059879603646245`, `62.322079179786805` | **Exact (`max_diff = 0.0000000000000000e+00`)** |
| `GET /api/v1/knowledge/2` | `id=2` | `id=2`, `title='PostgreSQL Persistent Runbook for Gateway Failover'` | **Yes (retrievable)** |
| `GET /api/v1/knowledge/search?tenantId=3&q=failover` | — | `['PostgreSQL Persistent Runbook for Gateway Failover']` | **Yes (searchable)** |

---

## Task 3: Postgres Knowledge Search Path Investigation

### Code Inspection Result
Checked `src/main/java/com/waypoint/api/KnowledgeController.java`, `src/main/java/com/waypoint/knowledge/KnowledgeSearchService.java`, `src/main/java/com/waypoint/knowledge/KnowledgeEntryRepository.java`, and searched `src/` for `tsvector|ts_rank|to_tsvector|plainto_tsquery|fallbackSearch|nativeQuery|searchEntries|EmbeddingService`:
- **Finding:** **There is NO PostgreSQL-specific `tsvector` / `ts_rank` / native full-text search path in the codebase.**
- `KnowledgeEntryRepository` exposes only `List<KnowledgeEntry> findByTenantId(Long tenantId);`.
- `KnowledgeController.search` (`lines 129–131`) unconditionally calls `knowledgeEntryRepository.findByTenantId(tenantId)` and passes the loaded entities into Java in-memory `KnowledgeSearchService.fallbackSearch(entries, q, tenantId)`, which performs case-insensitive `.contains(...)` substring matching on `title`, `tags`, `issuesFaced`, `solutionsUsed`, and `stepsFollowed`.

### Live Verification with `org.hibernate.SQL=DEBUG`
Restarted temporarily with `--spring.profiles.active=postgres --logging.level.org.hibernate.SQL=DEBUG` (`Started WaypointApplication in 10.076 seconds`), created 4 knowledge entries (`tenantId=4`, `entry_ids=[3, 4, 5, 6]`) with distinct wording (`PostgreSQL Authentication Pool Setup`, `Kubernetes Pod Memory Limit Fix`, `Webhook Delivery Retry Pipeline`, `Dashboard Table Accessibility Fix`), ran substring vs. English-stemmed queries, and stopped the debug server afterwards to revert SQL logging:

1. **Search API Results:**
   - `q='authentication'` (exact substring in `s-1`) -> `count=1`, `'PostgreSQL Authentication Pool Setup'` (`relevanceScore=87`)
   - `q='postgres pool'` (multi-word substring in `s-1`) -> `count=1`, `'PostgreSQL Authentication Pool Setup'` (`relevanceScore=54`)
   - `q='kubernetes heap'` (multi-word substring in `s-2`) -> `count=1`, `'Kubernetes Pod Memory Limit Fix'` (`relevanceScore=19`)
   - `q='authenticating'` (stemmed form of `authentication`, not a substring) -> **`count=0`, `[]`**
   - `q='configuring'` (stemmed form of `Configured`, not a substring) -> **`count=0`, `[]`**
   - `q='retrying'` (stemmed form of `retried`/`Retry`, not a substring) -> **`count=0`, `[]`**

2. **Exact Hibernate SQL Logged During `GET /api/v1/knowledge/search`:**
```sql
select
    ke1_0.id,
    ke1_0.created_at,
    ke1_0.created_by,
    ke1_0.issues_faced,
    ke1_0.solutions_used,
    ke1_0.steps_followed,
    ke1_0.tags,
    ke1_0.tenant_id,
    ke1_0.title,
    ke1_0.work_item_id 
from
    knowledge_entries ke1_0 
where
    ke1_0.tenant_id=?
```
Followed by per-entry eager attachment queries (`select a1_0.knowledge_entry_id, a1_0.id, ... from knowledge_attachments a1_0 where a1_0.knowledge_entry_id=?`). No `to_tsvector`, `plainto_tsquery`, `ts_rank`, or SQL text filter runs under the `postgres` profile.

---

## Task 4: Investigation of `"constraint ... does not exist, skipping"` Warnings

### Exact Warning Text Observed on First Creation (Empty Schema, Startup #1)
```text
2026-12-09T00:39:40.976+05:00  WARN 22344 --- [           main] o.h.engine.jdbc.spi.SqlExceptionHelper   : SQL Warning Code: 0, SQLState: 00000
2026-12-09T00:39:40.976+05:00  WARN 22344 --- [           main] o.h.engine.jdbc.spi.SqlExceptionHelper   : constraint "ukknd0b8e15v62dd6enug7q9rim" of relation "learned_weights" does not exist, skipping
2026-12-09T00:39:40.986+05:00  WARN 22344 --- [           main] o.h.engine.jdbc.spi.SqlExceptionHelper   : SQL Warning Code: 0, SQLState: 00000
2026-12-09T00:39:40.986+05:00  WARN 22344 --- [           main] o.h.engine.jdbc.spi.SqlExceptionHelper   : constraint "uk4moql6miwoh3w0drxa2gmjbll" of relation "tenants" does not exist, skipping
```
*(Same warning text also occurred on Round 4's initial creation on `2026-12-04`.)*

### Constraint Mapping Verified via `psql` (`\d learned_weights`, `\d tenants`)
1. **`"ukknd0b8e15v62dd6enug7q9rim"`** on relation **`learned_weights`** -> `UNIQUE CONSTRAINT, btree (tenant_id)` from `@Column(name = "tenant_id", nullable = false, unique = true)` in `LearnedWeights.java` (line 13).
2. **`"uk4moql6miwoh3w0drxa2gmjbll"`** on relation **`tenants`** -> `UNIQUE CONSTRAINT, btree (name)` from `@Column(nullable = false, unique = true)` in `Tenant.java` (line 12).

### Recurrence on Second Clean Startup
- **Appears once on first creation only; does NOT recur.**
- Startup #2 (`Started WaypointApplication in 10.336 seconds`) and Startup #3 (`Started WaypointApplication in 10.076 seconds`) against the already-initialized Postgres database both emitted **0** constraint warnings.
- **Cause:** During initial creation under Hibernate 6 `ddl-auto: update`, Hibernate emits `alter table if exists <table_name> drop constraint if exists <constraint_name>` before adding each unique constraint, triggering a PostgreSQL `SQLWarning` (`SQLState 00000`) when the table had no prior constraint. Once created, subsequent startups see both constraints in Postgres metadata and skip dropping/re-adding them *(only the four idempotent `alter column ... set data type TEXT` statements on `feedback_records.feature_snapshot` and `knowledge_entries.{issues_faced, solutions_used, steps_followed}` still run under `ddl-auto: update`)*.

---

## Items Not Run in Round 5
1. **Live OpenProject & Taiga server instances:** Not run.
2. **`waypoint_eval_extra.py` suites (`properties`, `robustness`, `load`, `inference`):** Not run against Postgres in Round 5.
3. **`docker compose up --build` for the full containerized `app` service:** Not run (`postgres` ran in Docker; Spring Boot ran on the host targeting `localhost:5432`).
4. **Human ranking evaluation study:** Not run.
5. **Changing `ddl-auto`, adding Flyway/Liquibase, or implementing Postgres `tsvector`/`ts_rank` search:** Not performed (restricted by Round 5 ground rules).
