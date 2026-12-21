# Home Audit Service

Spring Boot service that stores Home Stack login, API, email, and scheduled-activity events and exposes a recent-activity feed to administrators.

## Event and access model

- Producers send `POST /home/audit/events` with the `X-Audit-Key` header. The key must be supplied through `AUDIT_INGEST_API_KEY`; ingestion is disabled when it is unset.
- The dashboard reads `GET /home/audit/events?limit=100` with the `HOME_STACK_ACCESS_TOKEN` session cookie. The service forwards only that cookie to Home Auth for validation and requires the `ADMIN` or `ROLE_ADMIN` role on every read.
- Current producers cover successful dashboard login, Home API/email/ETL/search HTTP requests, email sends, scheduled refreshes, and hourly cache eviction.
- Records contain actor, event category, source, action, HTTP method/path, outcome, status code, and server-generated time. Producers must not send request bodies, query strings, tokens, email recipients, or message contents.
- The default profile uses an in-memory H2 database for local development. The `prod` profile uses MySQL and validates the schema created by the Liquibase migration.

## Run and test

```shell
mvn test
mvn spring-boot:run
```

Set `AUDIT_INGEST_API_KEY` to a strong secret for local event ingestion. Configure `AUDIT_AUTH_SERVICE_URL` when Home Auth is not available at its default local address.

## Container deployment

Build the jar and image from this directory after tests pass:

```shell
mvn clean package
docker build -t alokkusingh/home-audit-service:latest .
```

Before deploying, create `audit-secrets` in the `home-stack` namespace with a generated `api-key` value using the cluster's secret-management process. Apply Liquibase MySQL changeset `8` before deploying this service; the production profile validates the table and does not create or alter it. Then apply `yaml/home-audit-service.yaml`, `yaml/dashboard-nginx-config-map.yaml`, and `yaml/ingress.yaml` from the repository root.

Set the same `AUDIT_INGEST_API_KEY` on all event-producing services. The checked-in Kubernetes manifests reference the key from `audit-secrets`; they do not contain the secret value.