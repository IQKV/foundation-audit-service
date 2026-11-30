> ## 🤔 What is this service all about?
>
> - Centralized auditing microservice for the iQ Key Value platform.
> - Passive observation: consumes business events without intrusive changes to domain services.
> - Normalizes diverse platform events into a unified, queryable audit trail.
> - Make the project easy to maintain with **8 issue templates**.
> - Quick-start documentation
> - Manage issues with **20 issue labels**.
> - Make _community healthier_ with all the guides like code of conduct, contributing, support, security...

---

# 📋 iQ Key Value Audit Service

Centralized microservice for platform-wide event consumption, transformation, and storage. Acts as the source of truth for all activity logs across the iQ Key Value ecosystem.

## About

The Audit service is the compliance and observability backbone of the platform:

- **Passive Observation** — acts as a platform-wide observer by binding to the existing `iqkv.events` exchange; requires zero code changes in domain services for basic auditing
- **Event Transformation** — maps domain-specific data (e.g., `UserEvent`, `TenantEvent`) into a generic `AuditRecord` format with enriched technical context
- **Technical Context Enrichment** — captures client IP addresses and User-Agents propagated from the Gateway to provide a complete "who, when, where" for every action
- **Storage Isolation** — maintains its own dedicated database (PostgreSQL by default), ensuring that high-volume audit logging doesn't impact business-critical transactions
- **Extensible Architecture (SPI)** — persistence and context propagation are decoupled behind the `foundation-audit-spi` contract (`AuditLogService`, `AuditContextInterceptor`), so alternative audit backends can be plugged in without touching the domain layer
- **High-Sensitivity Tracking** — the single audit queue binds to the whole platform exchange, so explicit `audit.*` events are captured alongside regular domain events
- **Admin Search API** — provides a secured, paginated, and filterable API for Platform Administrators to review audit trails across all tenants

## Messaging & Integration

The Audit service binds two queues to the shared platform topic exchange `iqkv.events`.

### Consumption Bindings

| Queue                            | Binding          | Source                   | Description                                                               |
| :------------------------------- | :--------------- | :----------------------- | :------------------------------------------------------------------------ |
| `iqkv.audit.service.events`      | `#`              | All services             | Passive capture of every event; each is normalized into an `AuditRecord`. |
| `iqkv.audit.tenant.provisioning` | `tenant.created` | `foundation-iam-service` | Runs Liquibase tenant migrations for a newly created tenant.              |

Failed deliveries are dead-lettered to `iqkv.audit.service.events.dlq` via the shared `iqkv.dlx`
exchange. Listeners never requeue a rejected message (bounded retry: 3 attempts with exponential
backoff) so a poison event cannot loop forever.

### Event Normalization

`AuditEventListener` transforms each raw payload into a standard `AuditEvent`:

- **action** — `eventType`, falling back to the AMQP routing key
- **tenantKey** — `tenantKey`, falling back to `tenantId`
- **entityType** — inferred from the routing-key prefix (`user.` → `USER`, `tenant.` → `TENANT`, `subscription.` → `SUBSCRIPTION`, `invoice.`/`payment.`/`refund.` → `INVOICE`, `auth.` → `AUTHENTICATION`, else `UNKNOWN`)
- **entityId** — first match from `externalSubscriptionId`, `externalInvoiceId`, `externalRefundId`, `userId`, `tenantId`, `email`, `id`
- **severity** — inferred from action keywords (`BANNED` → `CRITICAL`; payment/credential/deletion actions → `HIGH`; failed/unlock actions → `MEDIUM`; default `LOW`)
- **details** — the full original payload, persisted as JSONB
- **actor** — enriched by the Gateway (`id`, `type`, `email`, `ipAddress`, `userAgent`, `impersonatorId`)

## Quick Links

- [API Documentation](./docs/api/README.md)
- [Architecture Overview](./docs/architecture/README.md)
- [Deployment Guide](./docs/deployment/README.md)
- [Contributing Guidelines](.github/CONTRIBUTING.md)

## API

Base path: `/api/v1/audit/admin/logs`

### Audit Log Management — `/api/v1/audit/admin/logs`

| Method | Path             | Auth                 | Description                                                                 |
| :----- | :--------------- | :------------------- | :-------------------------------------------------------------------------- |
| `GET`  | `/`              | JWT `PLATFORM_ADMIN` | Search audit logs (paginated; filter by `tenantKey`, `action`, `severity`). |
| `GET`  | `/stats/actions` | JWT `PLATFORM_ADMIN` | Counts of audit records grouped by action type.                             |
| `GET`  | `/{id}`          | JWT `PLATFORM_ADMIN` | Get a single audit record (full details, JSONB metadata) by UUID.           |

> Auth legend: `JWT PLATFORM_ADMIN` = valid Bearer token whose `authorities` claim contains `PLATFORM_ADMIN`.
> See [API Documentation](./docs/api/README.md) for parameters, pagination and error format.

## Tech Stack

- Java 25 / Spring Boot 4.2 (via the foundation Spring Boot parent POM)
- MyBatis 3.x (XML mappers, no JPA) + PostgreSQL 17
- Liquibase schema migrations (system + per-tenant), driven by `foundation-tenancy`
- RabbitMQ (passive event consumption via Spring AMQP)
- foundation-audit-model & foundation-audit-spi
- Spring Security OAuth2 Resource Server (JWT)
- Micrometer + Prometheus, Logstash JSON logging
- springdoc-openapi (Swagger UI)

## Observability

- **Actuator**: exposed on the management port `8081` — `health`, `info`, `metrics`, `prometheus`. Liveness and readiness probes are enabled (`/actuator/health/liveness`, `/actuator/health/readiness`).
- **Metrics**: Micrometer with the Prometheus registry (`/actuator/prometheus`). The service exposes the standard JVM, HTTP and Spring Boot metrics; no custom business metrics are registered.
- **Logging**: structured JSON logs via the Logstash encoder (`logback-spring.xml`), tagged with the `correlationId` taken from `X-Correlation-ID`.
- **Dashboards**: a JVM dashboard is provisioned from `docker/grafana/provisioning/dashboards` against the bundled Prometheus datasource (used by the local `docker compose` stack).

## Prerequisites

- JDK 25 (Eclipse Temurin)
- Maven 3.9+
- Node.js >= 22.15.0 & pnpm >= 10.33.2 (git hooks)
- Docker & Docker Compose

## Quick Start

```bash
# Clone the repository
git clone https://github.com/IQKV/foundation-audit-service.git
cd foundation-audit-service

# Install git hooks
pnpm install

# Copy environment variables
cp .env.example .env.local
# Edit .env.local — defaults work for local Docker setup

# Start infrastructure dependencies (PostgreSQL, RabbitMQ)
docker compose up -d

# Run the service from your IDE or CLI (activates the local profile + DevTools)
./mvnw spring-boot:run -Plocal
# → API:      http://localhost:8080
# → Actuator: http://localhost:8081/actuator/health
# → Swagger:  http://localhost:8080/swagger-ui.html
```

## Environment Variables

| Variable                 | Default                     | Description                                                             |
| :----------------------- | :-------------------------- | :---------------------------------------------------------------------- |
| `DB_HOST`                | `localhost`                 | PostgreSQL host                                                         |
| `DB_PORT`                | `5432`                      | PostgreSQL port                                                         |
| `DB_NAME`                | `auditservice`              | Database name                                                           |
| `DB_USERNAME`            | `svc_audit_dba`             | Database user                                                           |
| `DB_PASSWORD`            | `svc_audit_dba`             | Database password                                                       |
| `RABBITMQ_HOST`          | `localhost`                 | RabbitMQ host                                                           |
| `RABBITMQ_PORT`          | `5672`                      | RabbitMQ AMQP port                                                      |
| `RABBITMQ_USERNAME`      | `svc_audit_rmq`             | RabbitMQ user                                                           |
| `RABBITMQ_PASSWORD`      | `svc_audit_rmq`             | RabbitMQ password                                                       |
| `JWT_JWKS_URI`           | _(blank)_                   | IAM JWKS endpoint (deployed/K8s). Mutually exclusive with the PEM below |
| `JWT_PUBLIC_KEY_PATH`    | `classpath:keys/public.pem` | RSA public key PEM used to verify JWTs in local dev / tests             |
| `ROLLOUT_MODE`           | `MULTI_TENANT`              | Platform mode: `MULTI_TENANT` or `SINGLE_TENANT`                        |
| `SPRING_PROFILES_ACTIVE` | `local`                     | Active Spring profile                                                   |

> Copy `.env.example` to `.env.local` / `.env.uat` / `.env.prd` and fill in values per environment. The defaults match the local Docker Compose setup — no edits needed for first-run.
>
> Exactly one of `JWT_JWKS_URI` or `JWT_PUBLIC_KEY_PATH` must be set; startup fails if both (or neither) are provided.

## Maven Commands

```bash
# Build and test (skip Checkstyle during development)
./mvnw clean verify -Dcheckstyle.skip=true

# Run tests only
./mvnw test -Dcheckstyle.skip=true

# Explicit Checkstyle check
./mvnw checkstyle:check

# Coverage report → target/site/jacoco/index.html
./mvnw jacoco:report

# Production build
./mvnw clean package -Pproduction
```

## Docker

The project provides two Docker Compose configurations for different workflows:

### 1. Infrastructure-only (Local IDE Development)

Starts only the database and message broker. The Audit service is expected to be run from your IDE or CLI.

```bash
docker compose up -d
```

### 2. Full Stack (Containerized Development)

Starts the entire stack including the Audit service container.

```bash
# Build image
docker build -t iqkv/foundation-audit-service:latest .

# Run everything
docker compose -f compose.container.yaml up -d
```

## Monitoring

| Endpoint                   | Description                      |
| :------------------------- | :------------------------------- |
| `GET /actuator/health`     | Liveness + readiness probes      |
| `GET /actuator/info`       | Build info and platform metadata |
| `GET /actuator/metrics`    | Application metrics              |
| `GET /actuator/prometheus` | Prometheus scrape endpoint       |
| `GET /swagger-ui.html`     | API documentation                |

## Project Structure

```
src/main/java/com/iqkv/foundation/auditservice/
├── audit/                     # Core bounded context (DDD onion layout)
│   ├── domain/                # AuditRecord entity, AuditStore port
│   ├── application/           # AuditLogOrchestrator (implements AuditLogService)
│   │   └── dto/               # AuditActionCount DTO
│   └── adapter/in/rest/       # AuditSearchRestResource (Admin API)
├── infrastructure/
│   ├── config/                # Spring, RabbitMQ, MyBatis, Jackson, Web, ShedLock, i18n
│   ├── messaging/             # AuditEventListener, TenantProvisioningConsumer
│   ├── persistence/           # AuditMapper (+ XML), MyBatisAuditStore, JsonbTypeHandler
│   └── security/              # SecurityConfig, CorrelationIdFilter, JwtClaimNames
├── tenancy/                   # TenantExtractionFilter, tenant context at the edge
├── shared/exception/          # Common exceptions
└── AuditServiceApplication.java
```

## License

This project is licensed under the Apache License. See the [LICENSE](LICENSE) file for details.

## Contributing

Please read our [Contributing Guidelines](.github/CONTRIBUTING.md) and [Code of Conduct](.github/CODE_OF_CONDUCT.md).

---

## 🧩 Boilerplate Architecture

- **Passive Consumption**: Spring AMQP `@RabbitListener` on the `iqkv.audit.service.events` queue, bound with `#` to the shared `iqkv.events` exchange, captures platform-wide events without modifying source microservices
- **Persistence**: MyBatis with XML mappers + PostgreSQL; a custom `JsonbTypeHandler` stores dynamic event metadata; Liquibase manages system and per-tenant schemas through `foundation-tenancy`
- **Security**: Spring Security + OAuth2 Resource Server; the administrative API is restricted to the `PLATFORM_ADMIN` authority
- **SPI Pattern**: Persistence and context propagation are decoupled via `foundation-audit-spi` (`AuditLogService`, `AuditContextInterceptor`)
- **Observability**: Micrometer + Prometheus; structured JSON logging with the Logstash encoder; health probes for Kubernetes readiness/liveness
- **Quality Tools**: Checkstyle, JaCoCo (60% gate), ArchUnit, commit convention enforcement

> See [AGENTS.md](AGENTS.md) for repository structure, DDD patterns, and agent guidelines.
