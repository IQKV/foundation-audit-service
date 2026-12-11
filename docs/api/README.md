## 📜 API Documentation

Administrative HTTP API for querying the platform-wide audit trail.

## Base Path

```
/api/v1/audit/admin/logs
```

Implemented by [AuditSearchRestResource](../../src/main/java/com/iqkv/foundation/auditservice/audit/adapter/in/rest/AuditSearchRestResource.java).

## Authentication

All endpoints are protected by `@PreAuthorize("hasAuthority('PLATFORM_ADMIN')")`. The service is an
OAuth2 Resource Server that verifies JWTs issued by `foundation-iam-service`:

- The caller must send a valid `Authorization: Bearer <jwt>` header.
- Granted authorities are read from the `authorities` JWT claim and must contain `PLATFORM_ADMIN`.
- Admin paths (`/api/v1/audit/admin/**`) are **exempt from tenant extraction** — they are
  intended for cross-tenant oversight. Tenant scoping is applied per query via the optional
  `tenantKey` parameter.
- Requests without a valid token return `401`; valid tokens lacking `PLATFORM_ADMIN` return `403`.

Two JWT verification modes are supported (exactly one must be configured):

| Mode           | Property                        | When to use                        |
| :------------- | :------------------------------ | :--------------------------------- |
| JWKS URI       | `iqkv.auth.jwt.jwks-uri`        | Deployed (K8s) — auto key rotation |
| RSA public key | `iqkv.auth.jwt.public-key-path` | Local development and tests        |

## Interactive Documentation

When enabled (non-production profiles):

| Resource     | URL                |
| :----------- | :----------------- |
| Swagger UI   | `/swagger-ui.html` |
| OpenAPI JSON | `/api-docs`        |

Both are disabled in the `prd` profile (`springdoc.api-docs.enabled=false`).

## Pagination & Sorting

The search endpoint accepts standard Spring Data `Pageable` query parameters:

| Parameter | Default           | Description                                                                                                        |
| :-------- | :---------------- | :----------------------------------------------------------------------------------------------------------------- |
| `page`    | `0`               | Zero-based page index                                                                                              |
| `size`    | `20`              | Page size                                                                                                          |
| `sort`    | `occurredAt,desc` | Sort clause, e.g. `sort=action,asc`. Allowed fields: `occurredAt`, `action`, `entityType`, `tenantKey`, `severity` |

Responses are serialized using Spring Data's DTO-based page representation
(`spring.data.web.pageable` `VIA_DTO`), so the body shape is:

```json
{
    "content": [{ "...": "AuditRecord" }],
    "page": { "size": 20, "number": 0, "totalElements": 137, "totalPages": 7 }
}
```

## Error Format

All errors use RFC 7807 `application/problem+json` produced by `GlobalExceptionHandler`:

```json
{
    "type": "about:blank",
    "title": "Forbidden",
    "status": 403,
    "detail": "Access Denied",
    "instance": "/api/v1/audit/admin/logs",
    "correlationId": "0f5c1e9a-...",
    "requestId": "req-9c3f1a2b"
}
```

Every response echoes the `X-Correlation-ID` request header (generated when absent); the same value
is logged and returned in the `correlationId` property.

## Endpoints

### 1. Search audit logs

```
GET /api/v1/audit/admin/logs
```

Returns a paginated list of audit records, optionally filtered.

| Param                  | Type   | Required | Description                                             |
| :--------------------- | :----- | :------- | :------------------------------------------------------ |
| `tenantKey`            | string | no       | Filter by tenant key                                    |
| `action`               | string | no       | Filter by exact action, e.g. `auth.signin.attempt`      |
| `severity`             | string | no       | Filter by severity: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL` |
| `page`, `size`, `sort` | —      | no       | Pagination / sorting (see above)                        |

**Response `200`** — page of `AuditRecord` objects (see schema below).

```bash
curl -H "Authorization: Bearer $TOKEN" \
     "http://localhost:8080/api/v1/audit/admin/logs?tenantKey=t_abcd1234&severity=HIGH&page=0&size=20&sort=occurredAt,desc"
```

---

### 2. Action statistics

```
GET /api/v1/audit/admin/logs/stats/actions
```

Returns counts of audit records grouped by action type.

| Param       | Type   | Required | Description          |
| :---------- | :----- | :------- | :------------------- |
| `tenantKey` | string | no       | Filter by tenant key |

**Response `200`**

```json
[
    { "action": "auth.signin.attempt", "count": 4213 },
    { "action": "user.updated", "count": 812 }
]
```

---

### 3. Get audit record details

```
GET /api/v1/audit/admin/logs/{id}
```

Returns the full record for a single audit entry.

| Param | Type | Required | Description       |
| :---- | :--- | :------- | :---------------- |
| `id`  | UUID | path     | Audit record UUID |

**Responses**

| Status | Description                        |
| :----- | :--------------------------------- |
| `200`  | The audit record                   |
| `404`  | No record found for the given UUID |

```bash
curl -H "Authorization: Bearer $TOKEN" \
     "http://localhost:8080/api/v1/audit/admin/logs/3f1c2b8e-9d4a-4f7c-8b21-6a5e0d9c1234"
```

## AuditRecord Schema

| Field            | Type    | Description                                                                                    |
| :--------------- | :------ | :--------------------------------------------------------------------------------------------- |
| `id`             | UUID    | Record identifier (assigned on ingestion)                                                      |
| `action`         | string  | Normalized action, e.g. `user.created`, `auth.signin.attempt`                                  |
| `entityType`     | string  | Infered subject type: `USER`, `TENANT`, `SUBSCRIPTION`, `INVOICE`, `AUTHENTICATION`, `UNKNOWN` |
| `entityId`       | string  | Subject identifier (user id, invoice id, email, ...)                                           |
| `actorId`        | string  | Acting principal id                                                                            |
| `actorType`      | string  | Actor type (e.g. `USER`, `SYSTEM`)                                                             |
| `actorEmail`     | string  | Actor email                                                                                    |
| `actorIp`        | string  | Client IP captured from the Gateway                                                            |
| `actorUa`        | string  | Client User-Agent captured from the Gateway                                                    |
| `impersonatorId` | string  | Id of the impersonating principal, when applicable                                             |
| `tenantKey`      | string  | Owning tenant key                                                                              |
| `severity`       | enum    | `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`                                                            |
| `details`        | object  | Full original event payload, stored as JSONB                                                   |
| `occurredAt`     | instant | Event timestamp (UTC)                                                                          |
| `correlationId`  | string  | Correlation id propagated from the originating request                                         |

The schema mirrors the `audit_logs` table created by the Liquibase changeset
`db/changelog/system/20260703125904-create-shedlock-table.xml`.
