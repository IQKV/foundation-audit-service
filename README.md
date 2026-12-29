> ## What is this template all about?
>
> A production-ready starter kit that comes with the routine checks already in place — CI build, commit-message and pull-request title validation, and automated dependency updates. It lets you start from working functionality rather than wiring the basics from scratch.

---

# iQ Key Value Audit Service

Centralized microservice for platform-wide event consumption, transformation, and storage.
Acts as the source of truth for all activity logs across the iQ Key Value ecosystem.

![CI](https://img.shields.io/github/actions/workflow/status/IQKV/foundation-audit-service/build-maven-project.yml?label=CI)
![License](https://img.shields.io/github/license/IQKV/foundation-audit-service)

## Quick Links

- [API Documentation](./docs/api/README.md)
- [Architecture Overview](./docs/architecture/README.md)
- [Deployment Guide](./docs/deployment/README.md)
- [Contributing Guidelines](.github/CONTRIBUTING.md)

---

## What this service does

The Audit service is the compliance and observability backbone of the platform. It binds
passively to the shared `iqkv.events` RabbitMQ exchange and captures every event published
by any platform service — with zero code changes required in those services.

Each raw event is transformed into a standardized `AuditRecord` with enriched context:
the client IP and User-Agent are propagated from the Gateway headers, entity type and
severity are inferred from the routing key and action keywords, and the full original
payload is stored as JSONB for complete traceability. The result is a searchable,
paginated audit trail queryable by platform administrators.

The service maintains its own dedicated database, keeping high-volume audit writes isolated
from business-critical transactions. Persistence and context propagation are decoupled
behind the `foundation-audit-spi` contract, so alternative audit backends can be plugged
in without touching the domain layer.

---

## Messaging & Integration

The Audit service binds two queues to the shared platform topic exchange `iqkv.events`.

### Consumption bindings

| Queue                            | Binding          | Source       | Description                                                           |
| -------------------------------- | ---------------- | ------------ | --------------------------------------------------------------------- |
| `iqkv.audit.service.events`      | `#`              | All services | Passive capture of every event; each normalized into an `AuditRecord` |
| `iqkv.audit.tenant.provisioning` | `tenant.created` | IAM service  | Runs Liquibase tenant migrations for a newly created tenant           |

Failed deliveries are dead-lettered to `iqkv.audit.service.events.dlq` via `iqkv.dlx`
after 3 attempts with exponential backoff — a poison event cannot loop forever.

### Event normalization

`AuditEventListener` transforms each raw payload into a standard `AuditEvent`:

- **action** — `eventType`, falling back to the AMQP routing key
- **tenantKey** — `tenantKey`, falling back to `tenantId`
- **entityType** — inferred from routing-key prefix (`user.` → `USER`, `tenant.` → `TENANT`,
  `subscription.` → `SUBSCRIPTION`, `invoice.`/`payment.`/`refund.` → `INVOICE`,
  `auth.` → `AUTHENTICATION`, else `UNKNOWN`)
- **entityId** — first match from `externalSubscriptionId`, `externalInvoiceId`,
  `externalRefundId`, `userId`, `tenantId`, `email`, `id`
- **severity** — inferred from action keywords (`BANNED` → `CRITICAL`; payment/credential/
  deletion → `HIGH`; failed/unlock → `MEDIUM`; default `LOW`)
- **details** — full original payload persisted as JSONB
- **actor** — enriched by the Gateway (`id`, `type`, `email`, `ipAddress`, `userAgent`,
  `impersonatorId`)

---

## API

Base path: `/api/v1/audit/admin/logs`

| Method | Path             | Auth                 | Description                                                                |
| ------ | ---------------- | -------------------- | -------------------------------------------------------------------------- |
| `GET`  | `/`              | JWT `PLATFORM_ADMIN` | Search audit logs (paginated; filter by `tenantKey`, `action`, `severity`) |
| `GET`  | `/stats/actions` | JWT `PLATFORM_ADMIN` | Counts of audit records grouped by action type                             |
| `GET`  | `/{id}`          | JWT `PLATFORM_ADMIN` | Get a single audit record (full details, JSONB metadata) by UUID           |

See [docs/api/README.md](./docs/api/README.md) for parameters, pagination, and error format.

---

## Tech Stack

- Java 25 / Spring Boot 4.2 (via the foundation Spring Boot parent POM)
- MyBatis + PostgreSQL 17 · Liquibase (system + per-tenant migrations)
- RabbitMQ (passive event consumption via Spring AMQP)
- `foundation-audit-model` & `foundation-audit-spi`
- Spring Security OAuth2 Resource Server (JWT)
- Micrometer + Prometheus · springdoc-openapi

---

## Prerequisites

- JDK 25 (Eclipse Temurin)
- Maven 3.9+
- Node.js >= 22.15.0 & pnpm >= 10.33.2 (git hooks)
- Docker & Docker Compose

## Quick Start

```bash
git clone https://github.com/IQKV/foundation-audit-service.git
cd foundation-audit-service

pnpm install          # git hooks

cp .env.example .env.local
# Edit .env.local — defaults work for local Docker setup

docker compose up -d  # PostgreSQL, RabbitMQ

./mvnw spring-boot:run -Plocal
# → API:      http://localhost:8080
# → Actuator: http://localhost:8081/actuator/health
# → Swagger:  http://localhost:8080/swagger-ui.html
```

## Environment Variables

| Variable                 | Default                     | Description                                                            |
| ------------------------ | --------------------------- | ---------------------------------------------------------------------- |
| `DB_HOST`                | `localhost`                 | PostgreSQL host                                                        |
| `DB_PORT`                | `5432`                      | PostgreSQL port                                                        |
| `DB_NAME`                | `auditservice`              | Database name                                                          |
| `DB_USERNAME`            | `svc_audit_dba`             | Database user                                                          |
| `DB_PASSWORD`            | `svc_audit_dba`             | Database password                                                      |
| `RABBITMQ_HOST`          | `localhost`                 | RabbitMQ host                                                          |
| `RABBITMQ_PORT`          | `5672`                      | RabbitMQ AMQP port                                                     |
| `RABBITMQ_USERNAME`      | `svc_audit_rmq`             | RabbitMQ user                                                          |
| `RABBITMQ_PASSWORD`      | `svc_audit_rmq`             | RabbitMQ password                                                      |
| `JWT_JWKS_URI`           | _(blank)_                   | IAM JWKS endpoint (K8s); mutually exclusive with `JWT_PUBLIC_KEY_PATH` |
| `JWT_PUBLIC_KEY_PATH`    | `classpath:keys/public.pem` | RSA public key PEM for local dev / tests                               |
| `ROLLOUT_MODE`           | `MULTI_TENANT`              | `MULTI_TENANT` or `SINGLE_TENANT`                                      |
| `SPRING_PROFILES_ACTIVE` | `local`                     | Active Spring profile                                                  |

> Copy `.env.example` to `.env.local` / `.env.uat` / `.env.prd`. Exactly one of
> `JWT_JWKS_URI` or `JWT_PUBLIC_KEY_PATH` must be set; startup fails otherwise.

## Maven Commands

```bash
./mvnw clean verify -Dcheckstyle.skip=true   # Build and test
./mvnw test -Dcheckstyle.skip=true           # Tests only
./mvnw checkstyle:check                       # Explicit style check
./mvnw jacoco:report                          # Coverage → target/site/jacoco/
./mvnw clean package -Pproduction            # Production build
```

## Docker

```bash
# Infrastructure only (run service from IDE)
docker compose up -d

# Full stack including service container
docker build -t iqkv/foundation-audit-service:latest .
docker compose -f compose.container.yaml up -d
```

## Monitoring

| Endpoint                   | Description                      |
| -------------------------- | -------------------------------- |
| `GET /actuator/health`     | Liveness + readiness probes      |
| `GET /actuator/info`       | Build info and platform metadata |
| `GET /actuator/prometheus` | Prometheus scrape endpoint       |
| `GET /swagger-ui.html`     | Swagger UI                       |

Structured JSON logs via the Logstash encoder, tagged with `correlationId` from
`X-Correlation-ID`. A JVM Grafana dashboard is provisioned from
`docker/grafana/provisioning/dashboards`.

## Project Structure

```
src/main/java/com/iqkv/foundation/auditservice/
├── audit/                     # Core bounded context (DDD onion layout)
│   ├── domain/                # AuditRecord entity, AuditStore port
│   ├── application/           # AuditLogOrchestrator + dto/
│   └── adapter/in/rest/       # AuditSearchRestResource (Admin API)
├── infrastructure/
│   ├── config/                # Spring, RabbitMQ, MyBatis, Jackson, Web, ShedLock, i18n
│   ├── messaging/             # AuditEventListener, TenantProvisioningConsumer
│   ├── persistence/           # AuditMapper (+ XML), MyBatisAuditStore, JsonbTypeHandler
│   └── security/              # SecurityConfig, CorrelationIdFilter, JwtClaimNames
├── tenancy/                   # TenantExtractionFilter
├── shared/exception/          # Common exceptions
└── AuditServiceApplication.java
```

> See [AGENTS.md](AGENTS.md) for repository structure, DDD patterns, and agent guidelines.

---

## License

Apache License 2.0 — see [LICENSE](LICENSE).

## Contributing

[Contributing Guidelines](.github/CONTRIBUTING.md) · [Code of Conduct](.github/CODE_OF_CONDUCT.md)
