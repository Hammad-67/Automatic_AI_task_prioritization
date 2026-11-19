# Waypoint

Waypoint is a modular platform for software project managers that combines prioritization and organizational knowledge retention.

## Tech decisions

- Backend: Java 17, Spring Boot 3.3.3, Maven
- Persistence: H2 by default; PostgreSQL via the `postgres` profile with `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`
- Auth: custom API-key authentication using SHA-256 hashed keys on each request
- Frontend: a single dashboard file loaded from a local HTTP server using React 18 + Babel Standalone and the classic JSX transform
- Knowledge attachments are stored on disk under `./knowledge-attachments` unless overridden via `waypoint.knowledge.storage-dir`
- Embeddings are intentionally a no-op deterministic hash implementation until a real model is enabled

## Run

1. `mvn clean package`
2. `java -jar target/waypoint-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo`
3. `mvn test`
4. Open `ui/dashboard.html` via a local HTTP server, for example: `python -m http.server 8000` from the project root, then visit `http://localhost:8000/ui/dashboard.html`

The app listens on port `8081` by default to avoid conflicts with other local services. Update the connection in the dashboard if you change the port.

## Example curl calls

### Create tenant
`curl -X POST http://localhost:8081/api/v1/admin/tenants -H "X-Admin-Secret: change-me" -H "Content-Type: application/json" -d '{"name":"demo"}'`

### Prioritize tasks
`curl -X POST http://localhost:8081/api/v1/prioritize -H "X-Api-Key: <api-key>" -H "Content-Type: application/json" -d '{"tenantId":1,"items":[{"id":1,"title":"Deploy payment gateway","description":"Critical security compliance outage affecting revenue SLA","status":"TODO","blockingCount":2,"businessValue":{"value":8,"status":"PROVIDED"},"stakeholderPriority":{"value":9,"status":"PROVIDED"},"effortEstimate":{"value":3,"status":"PROVIDED"}}]}'`

### Submit review
`curl -X POST http://localhost:8081/api/v1/review -H "X-Api-Key: <api-key>" -H "Content-Type: application/json" -d '{"tenantId":1,"batchId":"demo-batch","decisions":[{"workItemId":1,"reviewStatus":"CONFIRMED","managerRank":1}]}'`

### Create knowledge entry
`curl -X POST http://localhost:8081/api/v1/knowledge -H "X-Api-Key: <api-key>" -H "Content-Type: application/json" -d '{"tenantId":1,"workItemId":1,"title":"Deploy Payment Gateway","stepsFollowed":"1. Validate staging configuration\n2. Roll out release\n3. Verify webhook retries","issuesFaced":"Webhook timeout after deploy because the backoff was too short.","solutionsUsed":"Added retries and increased timeout","tags":"payments,webhooks,deploy"}'`

### Search knowledge
`curl "http://localhost:8081/api/v1/knowledge/search?tenantId=1&q=webhook timeout" -H "X-Api-Key: <api-key>"`

## Demo profile

The app includes a demo seed activation under the `demo` Spring profile. Running the app with `--spring.profiles.active=demo` creates a demo tenant and prints the generated API key to the log, then seeds a few tasks and a knowledge entry based on the payment gateway example.

## Future work

- SaaS billing / subscription management
- Native mobile apps
- Enterprise SSO / advanced RBAC
- Conversational chatbot interface over the knowledge base
- Connectors beyond OpenProject and Taiga

## Non-goals

The project intentionally does not build SaaS billing, mobile apps, or enterprise identity solutions.
