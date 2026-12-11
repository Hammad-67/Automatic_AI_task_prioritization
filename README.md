# Waypoint

Waypoint is a modular platform for software project managers that combines prioritization and organizational knowledge retention.

## Tech decisions

- **Backend**: Java 17, Spring Boot 3.3.3, Maven
- **Persistence**: Spring Data JPA across all core state (`tenants`, `learned_weights`, `feedback_records`, `knowledge_entries`, `knowledge_attachments`). H2 by default; PostgreSQL via the `postgres` profile (`DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`).
- **Auth & CORS**: SHA-256 hashed per-tenant API keys (`X-Api-Key`), admin tenant bootstrap (`X-Admin-Secret`), high-precedence CORS filter covering 401/403 error responses as well as preflight `OPTIONS`.
- **PMO Connectors**: OpenProject v3 REST API (`GET /api/v3/work_packages`, `PATCH /api/v3/work_packages/{id}` with `lockVersion`) and Taiga REST API (`POST /api/v1/auth`, `GET /api/v1/userstories`, `PATCH /api/v1/userstories/{id}` with `version`) via Spring `RestClient`.
- **Frontend**: [ui/dashboard.html](ui/dashboard.html) served over HTTP (`python -m http.server 8095 --bind 127.0.0.1`), defaulting to `http://localhost:8080`, using native `<dialog>` modals and `<progress>` score bars.
- **Embeddings**: Deterministic hash baseline (`waypoint.embeddings.enabled=false` by default) paired with field-weighted keyword search.

## Architectural Findings & Research Limitations

1. **Batch-Dependent Normalization vs. Fixed Caps**:
   - Currently, `FeatureExtractor` scales `dependencyPressure` (`blockingCount / max(batch)`) and `effortFavorability` (`1 - effort / max(batch)`) relative to the maximum value in the current batch. This preserves relative discrimination and matches the `47.0` / `17.0` hand-calculated spec, **but causes rank reversal**: in property tests (`waypoint_eval_extra.py properties`), adding a single extreme outlier task swapped existing pairs in **98%** of batches (mean `3.47` of `45` pairs swapped). Switching to fixed domain caps (e.g. `13` story points, `5` blockers) would stabilize cross-batch ranks at the cost of altering batch-relative sensitivity.
2. **Effort Word-Count Heuristic (Negative Experimental Result)**:
   - Evaluated against `400` real Jira issues per project from the Deep-SE benchmark (`giseldo/deep-se`), `wordCount / 15.0` failed to beat a constant median-`3` baseline:
     - `usergrid`: Spearman `+0.281`, Engine MAE **`2.00`** vs. always-guess-`3` MAE **`0.89`**
     - `mesos`: Spearman `+0.023`, Engine MAE **`3.17`** vs. always-guess-`3` MAE **`1.47`**
   - Reason: real story points cluster tightly around the mode (`249/482` `usergrid` issues are `3.0`). The heuristic is therefore explicitly flagged as an uncalibrated placeholder in both the API rationale and the dashboard UI, and only contributes `5%` weight by default.
3. **API Boundary Range Policy**:
   - `businessValue` and `stakeholderPriority` are valid in `[1, 10]`. Minor off-by-one values near the boundary (`0` or `11`) are safely clamped, while wild out-of-range inputs (`< 0` or `> 12`, e.g. `-5` or `1000`) and negative `effortEstimate` / `blockingCount` are **rejected with HTTP `400`** so upstream connector bugs surface immediately instead of being silently masked.

## Run

1. `mvn package`
2. `java -jar target/waypoint-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo --server.port=8080`
3. Open `ui/dashboard.html` via a local HTTP server, e.g. `python -m http.server 8095 --bind 127.0.0.1`, then visit `http://127.0.0.1:8095/ui/dashboard.html`

- **Persistent File-Backed or Postgres Startup**:
  - **File-backed H2 (PostgreSQL mode)**:
    `java -jar target/waypoint-0.0.1-SNAPSHOT.jar --spring.datasource.url="jdbc:h2:file:./data/waypoint;MODE=PostgreSQL" --server.port=8080`
  - **PostgreSQL (`postgres` profile)**:
    `docker compose up -d postgres` and start with `--spring.profiles.active=postgres` (`DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`).

## Deploy on Northflank

Waypoint is configured for containerized PaaS deployment on Northflank (`Dockerfile`, dynamic `${PORT:8080}`, embedded dashboard served at `/`, health endpoint at `/health`, and automatic normalization of `postgres://` / `postgresql://` URIs):

1. **Create a PostgreSQL Addon** in your Northflank project (`PostgreSQL 16` recommended).
2. **Create a Combined Service** linked to your Git repository using the root **`Dockerfile`** (`EXPOSE 8080`). Choose at least **512 MB RAM** (1 GB recommended for JVM + Hibernate).
3. **Configure Environment Variables** on the service:
   - `SPRING_PROFILES_ACTIVE=postgres`
   - `ADMIN_BOOTSTRAP_SECRET=<strong-random-secret>` (do not keep defaults in production)
   - Link your PostgreSQL addon connection string (`POSTGRES_URI` or `DATABASE_URL`). `PostgresUrlEnvironmentPostProcessor` automatically converts `postgres://` or `postgresql://` addon URIs into `jdbc:postgresql://...` (or set `DATABASE_URL=jdbc:postgresql://<HOST>:<PORT>/<DB>`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD` explicitly).
   - *(Optional)* `KNOWLEDGE_STORAGE_DIR=/app/knowledge-attachments`
4. **Health Check & Storage**:
   - Set HTTP health check path to `/health` (returns `200 {"status":"ok"}`).
   - *(Optional)* Attach a Northflank Persistent Volume mounted at `/app/knowledge-attachments` so uploaded knowledge attachments survive redeploys.
5. **Access & Tenant Setup**:
   - Open your Northflank public URL (`https://<your-service>.code.run/`) directly for the **Dashboard UI** (its `Base URL` defaults automatically to the live origin).
   - Mint your first tenant via `POST https://<your-service>.code.run/api/v1/admin/tenants` with header `X-Admin-Secret: <your-secret>` and body `{"name":"my-team"}`. Save the returned `tenantId` and `apiKey`.
