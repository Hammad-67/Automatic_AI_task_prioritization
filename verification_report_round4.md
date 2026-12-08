# Waypoint Verification Report — Round 4 (Postgres Profile with Docker)

Generated: 2026-12-04 (Windows / PowerShell, working directory `D:\FYP 2`).
No source files, schemas, or `ddl-auto` settings were modified. No Flyway/Liquibase migrations were created. No git commit or git tag was made. `data/` and `knowledge-attachments/` were left untouched.

---

## Task 1: Baseline State, Docker & Configuration Inspection

### Git Baseline
- **`git log --oneline -3`:**
```text
4f92bfd Remove unused learning-rate helpers; align offline replica to lr=0.02
89a826a feat: add core prioritization services, PMO connectors, and knowledge base features
fd40356 No changes provided
```
- **Current commit:** `4f92bfd`
- **`git status --short`:** 0 tracked modified files; untracked verification reports and CSV/PNG evaluation outputs (`blackbox_lr001*`, `blackbox_lr002*`, `blackbox_lr002_live*`, `multirun_live*`, `verification_report.md`, `verification_report_round2.md`, `verification_report_round3.md`).

### Docker Desktop Versions & Daemon Status
- **`docker --version`:** `Docker version 29.9.3, build 5457199`
- **`docker compose version`:** `Docker Compose version v5.7.0`
- **`docker info`:** Confirmed running (`Server Version: 29.9.3`, OS `Docker Desktop`, kernel `6.18.58.1-microsoft-standard-WSL2`, `8` CPUs, `7.662GiB` memory, `Containers: 0`, `Images: 0`).

### Configuration Inspection
- **`src/main/resources/application-postgres.yml`:**
  - Datasource URL: `${DATABASE_URL:jdbc:postgresql://localhost:5432/waypoint}` (`driver-class-name: org.postgresql.Driver`, default username/password via `DATABASE_USERNAME` / `DATABASE_PASSWORD`)
  - Hibernate `ddl-auto`: **`update`** (not `validate`)
  - Dialect / SQL formatting: `org.hibernate.dialect.PostgreSQLDialect`, `format_sql: true`
- **`docker-compose.yml`:**
  - Postgres service name: **`postgres`**
  - Postgres image version: **`postgres:16`** (`POSTGRES_DB: waypoint`, `POSTGRES_USER: waypoint`, `POSTGRES_PASSWORD: waypoint`, port `5432:5432`, named volume `postgres_data:/var/lib/postgresql/data`; no `healthcheck` block configured)
  - App service: builds `.` (`Dockerfile`), `SPRING_PROFILES_ACTIVE: postgres`, `DATABASE_URL: jdbc:postgresql://postgres:5432/waypoint`
- **`Dockerfile`:** Multi-stage build using `maven:3.9.9-eclipse-temurin-17` (`mvn -q -DskipTests package`) and runtime `eclipse-temurin:17-jre`.
- **`pom.xml`:** Spring Boot parent `3.3.3`, Java `17`, dependencies `spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`, `h2` (`runtime`), `postgresql` (`runtime`), `spring-boot-starter-test` (`test`). **Neither Flyway nor Liquibase is present in `pom.xml`.**

---

## Task 2: Start Postgres Only & Confirm Connectivity

Commands run:
```powershell
docker compose up -d postgres
docker compose ps
docker compose exec -T postgres psql -U waypoint -d waypoint -c "select version();"
```

Exact output summaries:
- `docker compose up -d postgres`: Pulled `postgres:16`, created volume `fyp2_postgres_data`, network `fyp2_default`, and started container `fyp2-postgres-1` (exit `0`).
- `docker compose ps`:
```text
NAME              IMAGE         COMMAND                  SERVICE    CREATED          STATUS          PORTS
fyp2-postgres-1   postgres:16   "docker-entrypoint.s…"   postgres   12 seconds ago   Up 11 seconds   0.0.0.0:5432->5432/tcp, [::]:5432->5432/tcp
```
*(Note: `docker-compose.yml` defines no `healthcheck`, so Compose reports `Up 11 seconds` rather than `(healthy)`.)*
- `select version();`:
```text
                                                       version                                                        
----------------------------------------------------------------------------------------------------------------------
 PostgreSQL 16.16 (Debian 16.16-1.pgdg13+1) on x86_64-pc-linux-gnu, compiled by gcc (Debian 14.2.0-19) 14.2.0, 64-bit
(1 row)
```

---

## Task 3: App Startup on `postgres` Profile Against Empty Database

### 1. Pre-Startup Empty Database Verification (`\dt`)
Command:
```powershell
docker compose exec -T postgres psql -U waypoint -d waypoint -c "\dt"
```
Output:
```text
Did not find any relations.
```

### 2. JAR Build & Startup Against Postgres
Commands:
```powershell
mvn -q package -DskipTests
$env:DATABASE_URL="jdbc:postgresql://localhost:5432/waypoint"; $env:DATABASE_USERNAME="waypoint"; $env:DATABASE_PASSWORD="waypoint"; $env:ADMIN_BOOTSTRAP_SECRET="HAMMAD"; java -jar target/waypoint-0.0.1-SNAPSHOT.jar --spring.profiles.active=postgres
```
- `mvn -q package -DskipTests` exited `0`.
- **Startup outcome:** **Succeeded (`Started WaypointApplication in 7.608 seconds`)** rather than failing with missing-table validation errors, because `application-postgres.yml` configures `spring.jpa.hibernate.ddl-auto: update` (so Hibernate created the tables automatically on startup).

Full startup output (all 42 lines):
```text

  .   ____          _            __ _ _
 /\\ / ___'_ __ _ _(_)_ __  __ _ \ \ \ \
( ( )\___ | '_ | '_| | '_ \/ _` | \ \ \ \
 \\/  ___)| |_)| | | | | || (_| |  ) ) ) )
  '  |____| .__|_| |_|_| |_\__, | / / / /
 =========|_|==============|___/=/_/_/_/

 :: Spring Boot ::                (v3.3.3)

2026-12-04T18:52:27.771+05:00  INFO 1908 --- [           main] com.waypoint.WaypointApplication         : Starting WaypointApplication v0.0.1-SNAPSHOT using Java 25.0.4.1 with PID 1908 (D:\FYP 2\target\waypoint-0.0.1-SNAPSHOT.jar started by hamma in D:\FYP 2)
2026-12-04T18:52:27.774+05:00  INFO 1908 --- [           main] com.waypoint.WaypointApplication         : The following 1 profile is active: "postgres"
2026-12-04T18:52:28.578+05:00  INFO 1908 --- [           main] .s.d.r.c.RepositoryConfigurationDelegate : Bootstrapping Spring Data JPA repositories in DEFAULT mode.
2026-12-04T18:52:28.672+05:00  INFO 1908 --- [           main] .s.d.r.c.RepositoryConfigurationDelegate : Finished Spring Data repository scanning in 81 ms. Found 4 JPA repository interfaces.
WARNING: A restricted method in java.lang.System has been called
WARNING: java.lang.System::load has been called by org.apache.tomcat.jni.Library in an unnamed module (jar:nested:/D:/FYP%202/target/waypoint-0.0.1-SNAPSHOT.jar/!BOOT-INF/lib/tomcat-embed-core-10.1.28.jar!/)
WARNING: Use --enable-native-access=ALL-UNNAMED to avoid a warning for callers in this module
WARNING: Restricted methods will be blocked in a future release unless native access is enabled

2026-12-04T18:52:29.674+05:00  INFO 1908 --- [           main] o.s.b.w.embedded.tomcat.TomcatWebServer  : Tomcat initialized with port 8080 (http)
2026-12-04T18:52:29.703+05:00  INFO 1908 --- [           main] o.apache.catalina.core.StandardService   : Starting service [Tomcat]
2026-12-04T18:52:29.703+05:00  INFO 1908 --- [           main] o.apache.catalina.core.StandardEngine    : Starting Servlet engine: [Apache Tomcat/10.1.28]
2026-12-04T18:52:29.762+05:00  INFO 1908 --- [           main] o.a.c.c.C.[Tomcat].[localhost].[/]       : Initializing Spring embedded WebApplicationContext
2026-12-04T18:52:29.763+05:00  INFO 1908 --- [           main] w.s.c.ServletWebServerApplicationContext : Root WebApplicationContext: initialization completed in 1937 ms
2026-12-04T18:52:29.846+05:00  INFO 1908 --- [           main] com.zaxxer.hikari.HikariDataSource       : HikariPool-1 - Starting...
2026-12-04T18:52:30.213+05:00  INFO 1908 --- [           main] com.zaxxer.hikari.pool.HikariPool        : HikariPool-1 - Added connection org.postgresql.jdbc.PgConnection@16da1abc
2026-12-04T18:52:30.217+05:00  INFO 1908 --- [           main] com.zaxxer.hikari.HikariDataSource       : HikariPool-1 - Start completed.
2026-12-04T18:52:30.242+05:00  INFO 1908 --- [           main] o.s.b.a.h2.H2ConsoleAutoConfiguration    : H2 console available at '/h2-console'. Database available at 'jdbc:postgresql://localhost:5432/waypoint'
2026-12-04T18:52:30.429+05:00  INFO 1908 --- [           main] o.hibernate.jpa.internal.util.LogHelper  : HHH000204: Processing PersistenceUnitInfo [name: default]
2026-12-04T18:52:30.556+05:00  INFO 1908 --- [           main] org.hibernate.Version                    : HHH000412: Hibernate ORM core version 6.5.2.Final
2026-12-04T18:52:30.664+05:00  INFO 1908 --- [           main] o.h.c.internal.RegionFactoryInitiator    : HHH000026: Second-level cache disabled
2026-12-04T18:52:31.410+05:00  INFO 1908 --- [           main] o.s.o.j.p.SpringPersistenceUnitInfo      : No LoadTimeWeaver setup: ignoring JPA class transformer
2026-12-04T18:52:31.507+05:00  WARN 1908 --- [           main] org.hibernate.orm.deprecation            : HHH90000025: PostgreSQLDialect does not need to be specified explicitly using 'hibernate.dialect' (remove the property setting and it will be selected by default)
2026-12-04T18:52:33.007+05:00  INFO 1908 --- [           main] o.h.e.t.j.p.i.JtaPlatformInitiator       : HHH000489: No JTA platform available (set 'hibernate.transaction.jta.platform' to enable JTA platform integration)
2026-12-04T18:52:33.146+05:00  WARN 1908 --- [           main] o.h.engine.jdbc.spi.SqlExceptionHelper   : SQL Warning Code: 0, SQLState: 00000
2026-12-04T18:52:33.146+05:00  WARN 1908 --- [           main] o.h.engine.jdbc.spi.SqlExceptionHelper   : constraint "ukknd0b8e15v62dd6enug7q9rim" of relation "learned_weights" does not exist, skipping
2026-12-04T18:52:33.155+05:00  WARN 1908 --- [           main] o.h.engine.jdbc.spi.SqlExceptionHelper   : SQL Warning Code: 0, SQLState: 00000
2026-12-04T18:52:33.156+05:00  WARN 1908 --- [           main] o.h.engine.jdbc.spi.SqlExceptionHelper   : constraint "uk4moql6miwoh3w0drxa2gmjbll" of relation "tenants" does not exist, skipping
2026-12-04T18:52:33.168+05:00  INFO 1908 --- [           main] j.LocalContainerEntityManagerFactoryBean : Initialized JPA EntityManagerFactory for persistence unit 'default'
2026-12-04T18:52:34.254+05:00  WARN 1908 --- [           main] JpaBaseConfiguration$JpaWebConfiguration : spring.jpa.open-in-view is enabled by default. Therefore, database queries may be performed during view rendering. Explicitly configure spring.jpa.open-in-view to disable this warning
2026-12-04T18:52:34.676+05:00  INFO 1908 --- [           main] o.s.b.w.embedded.tomcat.TomcatWebServer  : Tomcat started on port 8080 (http) with context path '/'
2026-12-04T18:52:34.694+05:00  INFO 1908 --- [           main] com.waypoint.WaypointApplication         : Started WaypointApplication in 7.608 seconds (process running for 8.248)
```

Notable observations from startup:
- Hibernate `ddl-auto: update` logged expected non-fatal SQL warnings while initializing unique constraints (`constraint "..." does not exist, skipping` on `learned_weights` and `tenants`) and deprecation warning `HHH90000025` for explicit `PostgreSQLDialect`.
- `H2ConsoleAutoConfiguration` remained active at `/h2-console` (`application.yml` sets `spring.h2.console.enabled: true` without disabling it in `application-postgres.yml`).

### 3. Post-Startup Tables & HTTP Check
```powershell
docker compose exec -T postgres psql -U waypoint -d waypoint -c "\dt"
```
Output:
```text
                 List of relations
 Schema |         Name          | Type  |  Owner   
--------+-----------------------+-------+----------
 public | feedback_records      | table | waypoint
 public | knowledge_attachments | table | waypoint
 public | knowledge_entries     | table | waypoint
 public | learned_weights       | table | waypoint
 public | tenants               | table | waypoint
(5 rows)
```
`curl.exe -s ... http://localhost:8080/api/v1/admin/tenants` returned `{"status":405,"error":"Method Not Allowed","path":"/api/v1/admin/tenants"}` (Spring MVC HTTP endpoint active on `8080`). The Java app process (`task-1330`) was then stopped cleanly, leaving `fyp2-postgres-1` running.

---

## Items Not Run in Round 4
1. **Dockerized `app` service (`docker compose up --build app`):** Not run (only `postgres` container was started via Compose; Java app ran on host with `--spring.profiles.active=postgres`).
2. **Functional / persistence tests against Postgres:** `waypoint_eval.py`, `waypoint_eval_extra.py`, and restart-persistence checks against PostgreSQL were not executed in Round 4.
3. **`ddl-auto: validate` + Flyway/Liquibase migrations:** Not present in repo and not added per Round 4 rules.
4. **Live OpenProject & Taiga servers and human ranking study:** Not run.
