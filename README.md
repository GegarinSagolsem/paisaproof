# PaisaProof

A double-entry payments ledger API in Java and Spring Boot, built around one promise: **a payment can never go through twice, and money is never created or lost.**

Customers open UPI-style accounts (`asha@paisaproof`) and send money to each other. Every transfer writes a matching debit and credit in MySQL inside one ACID transaction, every request carries an idempotency key so a retried payment is charged once, and every event lands in an append-only MongoDB audit trail.

```
POST /api/transfers   Idempotency-Key: rent-dec-2026
  first  -> 201 Created   (money moves)
  retry  -> 200 OK        Idempotent-Replayed: true   (same transfer, charged once)
  same key, different amount -> 409 IDEMPOTENCY_KEY_REUSED
```

## What it guarantees, and how

| Guarantee | How | Proved by |
| --- | --- | --- |
| No double charge on retry | Idempotency key per user, unique constraint in MySQL, request fingerprint (SHA-256) | `TransferApiIT`, `ConcurrencyIT.tenParallelRetriesOfOnePaymentChargeOnce` |
| No overspending under concurrency | `SELECT ... FOR UPDATE` row locks on both accounts | `ConcurrencyIT.twentyParallelPaymentsCanNeverOverspend` (10 succeed, 10 rejected, balance exactly 0) |
| No deadlocks | Accounts always locked in ascending id order | `ConcurrencyIT.paymentsInBothDirectionsAtOnceDoNotDeadlock` (40 opposite transfers at once) |
| Books always balance | Double-entry ledger; reconciliation checks debits = credits and each balance = sum of its entries | `/api/admin/reconciliation`, run after every concurrency test |
| Rejections are stable | Rejected transfers (insufficient funds, frozen account) are stored, so a retry gets the same answer | `TransferApiIT.insufficientFundsIsRejectedAndTheRetryGetsTheSameAnswer` |
| Only owners move their money | JWT auth with CUSTOMER / ADMIN roles; other users' accounts answer 404, not 403, so ids can't be probed | `TransferApiIT.cannotSpendFromAnotherUsersAccount` |
| Audit never lies | Audit events are written to MongoDB only after the MySQL transaction commits | `TransferApiIT.paymentsAndFailedLoginsLandInTheMongoAuditTrail` |

Money is stored as whole paise in a `BIGINT`, never as a floating-point number. Transfers are capped at the Rs 1,00,000 UPI per-transaction limit.

A Hibernate trap this code avoids: if an account entity is loaded *before* it is locked, the later `FOR UPDATE` query returns the stale cached copy and balances can be lost. The transfer engine resolves handles to ids only (`findIdByUpiHandle`) and loads accounts for the first time under the lock.

The concurrency tests were checked against a broken build: with the row lock removed, 2 of the 3 fail (overspending and an unbalanced ledger).

## Stack

Java 21 · Spring Boot 4 (Web MVC, Data JPA, Data MongoDB, Security, Validation, Actuator) · MySQL 8.4 + Flyway · MongoDB 7 · JWT (HS256) · JUnit 5, Mockito, AssertJ, Testcontainers · Docker, Docker Compose · Kubernetes manifests · Jenkins and GitHub Actions pipelines

## Run it

```bash
docker compose up --build          # MySQL, MongoDB and the API on http://localhost:8080
./scripts/demo.sh                  # deposit, a retried payment charged once, an overdraft rejected, reconciliation
```

The admin user is created on first start from `ADMIN_PASSWORD` (default `change-me-local-admin` for local use only).

## Tests

```bash
./mvnw test      # 49 unit tests (JUnit 5 + Mockito), no Docker needed
./mvnw verify    # + 17 integration tests against real MySQL and MongoDB in Testcontainers
```

## API

| Method | Path | Who |
| --- | --- | --- |
| POST | `/api/auth/register`, `/api/auth/login` | anyone |
| POST / GET | `/api/accounts`, `/api/accounts/{id}` | owner |
| GET | `/api/accounts/{id}/statement` | owner (entries with running balance) |
| POST | `/api/transfers` (header `Idempotency-Key`) | owner of the source account |
| GET | `/api/transfers/{id}` | sender, recipient |
| POST | `/api/admin/deposits` (header `Idempotency-Key`) | admin (paid out of the treasury account) |
| POST | `/api/admin/accounts/{id}/freeze`, `/unfreeze` | admin |
| GET | `/api/admin/audit?type=TRANSFER_COMPLETED`, `/api/admin/reconciliation` | admin |
| GET | `/actuator/health/liveness`, `/readiness` | anyone |

Errors are RFC 9457 problem responses with a stable `code` (`INSUFFICIENT_FUNDS`, `IDEMPOTENCY_KEY_REUSED`, `RECIPIENT_NOT_FOUND`, ...).

## Deploy

- `Jenkinsfile`: unit tests, integration tests, Docker image, `kubectl apply` + rolling update on `main`, with `rollout undo` on failure. Run end to end on a local Jenkins + kind cluster: all stages green, 66 tests reported ([how](ci/jenkins/README.md)).
- `.github/workflows/ci.yml`: the same tests and image build on every push and pull request.
- `k8s/`: namespace, secret (local demo values), MySQL and MongoDB with persistent volumes, and the API as 2 replicas with an init container that waits for MySQL, startup/liveness/readiness probes, a non-root security context and a zero-downtime rolling update. Deployed to a kind cluster; `scripts/demo.sh` passes against it.

Deploying 2 replicas found a real bug: both pods saw no admin user on first start and both inserted one; the unique constraint kept the data right, but the losing pod crashed. Startup now treats that as "already created" (`AdminBootstrapTest`).

## Project layout

```
src/main/java/dev/gegarin/paisaproof/
  transfer/   TransferProcessor (locking, rules, ledger writes), idempotency, API
  account/    accounts, ownership checks, freeze
  ledger/     ledger entries and the queries reconciliation uses
  audit/      MongoDB audit trail, written after commit
  auth/       JWT issue/verify, roles, admin bootstrap
  admin/      deposits, freeze, audit, reconciliation
src/main/resources/db/migration/   Flyway schema
```
