# MediChannel Backend — Test Report

## Historical run (11 November 2026)

**Command:** `./mvnw test`
**Result:** **53 tests · 0 failures · 0 errors · 0 skipped — BUILD SUCCESS**
**Date:** 11 November 2026
**Environment:** Java 21, Spring Boot 4.1.2, PostgreSQL 18.6 (local container)

---

## 1. Summary by class

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `MedichannelApplicationTests` | 1 | 0 | 0 | 0 |
| `RepositoryIntegrationTests` | 1 | 0 | 0 | 0 |
| `AppointmentPostgresIntegrationTests` | 1 | 0 | 0 | 0 |
| `AppointmentApiPostgresIntegrationTests` | 4 | 0 | 0 | 0 |
| `SecurityAuthorizationPostgresIntegrationTests` | 6 | 0 | 0 | 0 |
| `CorsAndWebSocketHandshakeTests` | 5 | 0 | 0 | 0 |
| `PatientDataProtectionServiceTests` | 5 | 0 | 0 | 0 |
| `UserAccountLockTests` | 4 | 0 | 0 | 0 |
| `ConsultationLifecyclePostgresIntegrationTests` (new) | 8 | 0 | 0 | 0 |
| `AdminPortalPostgresIntegrationTests` (new) | 6 | 0 | 0 | 0 |
| `WebSocketSecurityInterceptorTests` (new) | 12 | 0 | 0 | 0 |
| **TOTAL** | **53** | **0** | **0** | **0** |

Baseline was 27 tests; 26 tests were added. This table records the results
reported on 11 November 2026 and is retained as a historical snapshot.

---

## Latest validation (9 December 2026)

- `mvn clean -DskipTests package`: passed; main and test sources compiled.
- `mvn '-Dtest=*UnitTests' test`: 126 tests passed.
- `mvn -Dtest=ConsultationLifecyclePostgresIntegrationTests test`: could not
  start because PostgreSQL at `127.0.0.1:55432` refused the connection.

The table above is a historical run, not the result of the latest validation.

---

## 2. Current consultation integration-test coverage

`ConsultationLifecyclePostgresIntegrationTests` contains 15 tests. The class
compiles, but its PostgreSQL tests have not run in the current environment.

1. **Full lifecycle**
   Reception arrival and consultation start are rejected before payment; after
   simulated card payment, reception records `ARRIVED`, then the doctor starts
   (`IN_CONSULTATION`) and completes (`COMPLETED`).
   Asserts persisted status, payment status, all lifecycle timestamps, payment
   history, patient/doctor payment endpoints, and notification types. Repeated
   `start`/`complete`/`no-show` calls after completion return `409`
   (not `500`).
2. **Queue advancement** Physical reception-arrived appointments and eligible
   online `BOOKED` appointments advance in chronological order.
3. **No-show** An accepted, reception-arrived appointment can be recorded as
   `NO_SHOW`.
4. **Duplicate and terminal payments**
   Second payment on a paid appointment → `409`. Payment on a cancelled
   appointment → `409`.
5. **Consultation summaries**
   Non-assigned doctor → `403`; patient → `403`; assigned doctor before
   completion → `409`; successful creation returns decrypted clinical text;
   the database ciphertext does not contain the diagnosis; patient can read;
   unrelated patient → `403`; admin can read; update works; duplicate → `409`.
6. **Reviews**
   Before completion → `409`; non-owner → `403`; rating `0` → `400`; valid
   review → `201`; duplicate → `409`; patient history; public average and count;
   doctor receives `REVIEW_RECEIVED`.
7. **Chat privacy and integrity**
   Patient and assigned doctor can read history; another patient and an admin
   are rejected; messages persist with server-derived sender role/name; ordering
   is correct; third-party injection throws `ForbiddenOperationException`;
   cancelled appointment rejects new messages with `ConflictException`;
   `ConsultationAccessService` grants access only to the two participants.
8. **Notifications**
   Booking creates one unread notification; unread count; another user cannot
   mark it read (`404`); owner can; reception arrival creates a new unread item;
   mark-all-read clears it.
9. **Doctor portal restrictions**
   Customer/admin → `403` on `/api/v1/doctor/**`; doctor profile succeeds;
   doctor cannot use customer appointment routes.
10. **Patient profile update**
   `PUT /api/v1/patients/me` returns plaintext, while `first_name_encrypted`
   and `phone_encrypted` in PostgreSQL do not contain the submitted values.

### `AdminPortalPostgresIntegrationTests` — 6 tests

1. Customers/doctors/anonymous users are rejected from all admin routes.
2. Admin can list users, read a user, read stats, list appointments, read one
   appointment, list payments and per-appointment payments.
3. Admin cannot suspend or disable their own account (`409`), and remains active.
4. Suspending a customer blocks login (`401`) until the admin reactivates them.
5. Five failed logins lock an account; admin unlock clears the lock and login
   succeeds.
6. Role filtering works; an unknown role returns `400`.

### `WebSocketSecurityInterceptorTests` — 12 tests

- STOMP `CONNECT` without a Bearer token → rejected.
- Malformed/undecodable token → rejected.
- Unknown user, suspended user → rejected.
- Valid active user → authenticated principal with the **database** role.
- `/user/queue/notifications` subscription requires authentication; authenticated
  users are allowed.
- Arbitrary topic subscriptions are denied.
- Chat subscription/send are allowed only when `ConsultationAccessService`
  grants access.
- Unauthenticated/non-participant chat sends are denied.
- Arbitrary `SEND` destinations are denied.

---

## 3. How to reproduce

Prerequisites:

```bash
# Disposable local PostgreSQL used by the Postgres integration tests
docker run -d --name medichannel-v4-test \
  -e POSTGRES_PASSWORD=local_test_only_password \
  -e POSTGRES_DB=medichannel_test \
  -p 55432:5432 postgres:18
```

Then:

```bash
./mvnw test
```

Flyway creates the schema from V1–V9 on the empty database. Hibernate runs with
`ddl-auto=validate`, so any entity/migration mismatch fails the run.

The test database is **never** Neon/production. All credentials in test
configuration are local placeholders.

---

## 4. Coverage notes and gaps

- Tests are behavioural integration tests, not line-coverage reports. They
  exercise the real security filter chain, controllers, services, repositories,
  Flyway schema and PostgreSQL constraints.
- Not covered by automated tests:
  - A real browser/STOMP client handshake (interceptors are unit-tested;
    `/ws` HTTP handshake is covered as not-401/403).
  - Real payment gateway callbacks (no gateway exists).
  - Email delivery (no provider exists).
  - Concurrency racing on duplicate payments/reviews beyond database
    constraints and `DataIntegrityViolationException` handling.
- CI must provide the PostgreSQL container above, or the hard-coded test URL
  should be replaced with environment-driven properties.
