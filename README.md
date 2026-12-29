# PulseOps

PulseOps is a production-oriented operations platform built to demonstrate modern backend engineering with Java and Spring Boot.

## Current stack
- Java 21
- Spring Boot 3
- Maven
- Spring Security, Jakarta Validation, Spring Data JPA
- H2 for local development; PostgreSQL profile/configuration available
- Optional Redis caching
- Server-Sent Events (SSE) for live operational events

## Run locally

### Prerequisites
- JDK 21
- Apache Maven 3.9 or later

Verify the tools are available:

```bash
java -version
mvn -version
```

The default configuration uses an in-memory H2 database and seeds three local accounts. Set a password for each account before starting the application:

```bash
export PULSEOPS_VIEWER_PASSWORD='replace-with-a-local-password'
export PULSEOPS_OPERATOR_PASSWORD='replace-with-a-local-password'
export PULSEOPS_ADMIN_PASSWORD='replace-with-a-local-password'
mvn spring-boot:run
```

On Windows PowerShell, set the variables with `$env:PULSEOPS_VIEWER_PASSWORD = '...'` (and likewise for the operator and admin variables), then run `mvn spring-boot:run`.

The application starts at `http://localhost:8080`. Its versioned API base URL is:

```text
http://localhost:8080/api/v1
```

Run the complete verification suite (unit and integration tests):

```bash
mvn --batch-mode --no-transfer-progress verify
```

## Authentication and authorization

- `POST /api/v1/auth/register` creates a `VIEWER` account; registration never returns a password hash.
- `POST /api/v1/auth/login` validates credentials and returns a bearer token.
- `GET /api/v1/auth/me` returns the authenticated identity and role.
- `POST /api/v1/auth/logout` revokes the current in-memory session.
- Send protected requests with `Authorization: Bearer <token>`.

Roles:
- **VIEWER** — read service and incident data.
- **OPERATOR** — read and write service and incident data.
- **ADMIN** — operator capabilities plus service deletion.

Registration and login are public; operational API routes require the relevant permission. The current development user and session repositories are in-memory and are **not suitable for production** because data is lost on restart. See [the security model](docs/security-model.md) and [the authentication rollout notes](docs/authentication-rollout.md) for limitations and hardening requirements.

## API reference

### Health and operations
- `GET /api/v1/health` — application health response with request correlation ID.
- `GET /actuator/health`
- `GET /actuator/info`
- `GET /actuator/metrics`
- `GET /api/v1/events` — subscribes to the `text/event-stream` feed.
- `GET /api/v1/cache/metrics` — cache invalidation counters.

### Services

All service examples below use the base API URL `http://localhost:8080/api/v1`. First, log in as the local operator account to obtain a token:

```bash
curl --request POST http://localhost:8080/api/v1/auth/login \
  --header "Content-Type: application/json" \
  --data '{"username":"operator","password":"<PULSEOPS_OPERATOR_PASSWORD>"}'
```

The response contains `token`, `expiresAt`, `username`, and `role`. Copy the token value and use it as `<token>` in the following requests.

- `GET /api/v1/services` — list services, ordered by name.
- `GET /api/v1/services?status=DEGRADED` — filter by status.
- `GET /api/v1/services/{id}` — retrieve one service.
- `GET /api/v1/services/summary` — total, operational, degraded, and outage counts.
- `POST /api/v1/services` — create a service; requires write permission.
- `PATCH /api/v1/services/{id}/status` — update status; requires write permission.
- `DELETE /api/v1/services/{id}` — delete a service; requires admin permission.

Create a monitored service:

```bash
curl --request POST http://localhost:8080/api/v1/services \
  --header "Authorization: Bearer <token>" \
  --header "Content-Type: application/json" \
  --data '{
    "name": "payments-api",
    "description": "Processes customer payments"
  }'
```

A successful request returns HTTP `201 Created` and a service object:

```json
{
  "id": "generated-uuid",
  "name": "payments-api",
  "description": "Processes customer payments",
  "status": "OPERATIONAL"
}
```

List services:

```bash
curl http://localhost:8080/api/v1/services \
  --header "Authorization: Bearer <token>"
```

The response is a JSON array of service objects with the same fields shown above. Fetch one service by replacing `<service-id>` with the `id` returned when the service was created:

```bash
curl http://localhost:8080/api/v1/services/<service-id> \
  --header "Authorization: Bearer <token>"
```

### Incidents
- `GET /api/v1/incidents` — list incidents, optionally filtered by lifecycle, severity, or service.
- `GET /api/v1/incidents/page?page=0&size=20` — database-backed paginated incident search (maximum page size: 100).
- `GET /api/v1/incidents?filter=ACTIVE` — filter incidents.
- `GET /api/v1/incidents/{id}` — retrieve one incident.
- `GET /api/v1/incidents/{id}/activity` — read its append-only activity timeline, newest first.
- `GET /api/v1/incidents/{id}/activity/page?page=0&size=20` — database-backed, bounded activity history (maximum page size: 100); supports `action=CREATED|DETAILS_UPDATED|STATUS_CHANGED`.
- `GET /api/v1/incidents/summary` — counts by incident status.
- `POST /api/v1/incidents` — create an incident; requires write permission.
- `PATCH /api/v1/incidents/{id}` — update title, description, or severity; requires write permission.
- `PATCH /api/v1/incidents/{id}/status` — update incident status; requires write permission. Invalid or repeated transitions return `409 Conflict`; see the [incident lifecycle transition matrix](docs/operations/incident-activity-timeline.md#incident-status-transitions).

Incident activity records creation, detail edits, and status changes with an action code, actor, timestamp, and concise summary. In the PostgreSQL profile, lifecycle writes and activity records share a transaction. See the [activity timeline runbook](docs/operations/incident-activity-timeline.md).

Create-incident request:

```json
{
  "serviceId": "00000000-0000-0000-0000-000000000001",
  "title": "API latency",
  "description": "Latency increased above the normal threshold",
  "severity": "HIGH"
}
```

## Caching

PulseOps includes an opt-in Redis cache layer for high-frequency service and incident reads.

- Service lists, status-filtered lists, and summaries are cacheable.
- Incident lists, filtered lists, and summaries are cacheable.
- Service and incident mutations evict corresponding cache entries.
- Cached values use JSON serialization with a 60-second default TTL.
- Redis caching is disabled by default; enable `pulseops.cache.redis.enabled` when Redis is available.
- The cache health indicator contributes cache details to Actuator health.

## CI

GitHub Actions runs `mvn --batch-mode --no-transfer-progress verify` on pushes to `main` and pull requests targeting `main`. A green run applies only to the exact commit SHA shown on the workflow run; after merging, check the new `main` run as well.

## Request correlation IDs

Every request receives an `X-Request-Id` response header. A caller-provided value is preserved only when it contains 1–128 ASCII letters, digits, periods, underscores, colons, or hyphens. Missing or invalid values are replaced with a generated UUID. The resolved value is also stored in request context so API error responses can include it for support diagnostics.

Do not use request IDs as authentication credentials or include secrets or personal information in them. When reporting a server error, share the request ID and endpoint rather than stack traces or tokens.
