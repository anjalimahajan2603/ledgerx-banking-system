# VaultCore — Full-Stack Banking System

VaultCore is a full-stack banking system built around **transactional integrity** and **double-spend prevention under concurrency**. It combines JWT authentication, multiple accounts per customer, a **double-entry ledger**, **atomic money transfers with idempotency keys**, **rule-based fraud detection**, and an **admin audit dashboard**.

> Status: this repository is an MVP scaffold. The backend, frontend, database schema and Docker setup are implemented and wired together; see [Project Status / Roadmap](#project-status--roadmap) for what is done and what comes next.

---

## Overview

- Customers register and automatically receive a **Primary Checking** account funded by a demo welcome credit (posted as a balanced ledger transaction from a treasury account).
- Customers can open additional checking/savings accounts in any ISO currency and transfer money between accounts (including accounts owned by other users) in the same currency.
- Every movement of money is recorded as a `LedgerTransaction` with **two or more `LedgerEntry` postings** whose debits equal credits. Account balances are **derived** from the ledger — there is no mutable balance column to drift out of sync.
- Transfers require an `Idempotency-Key` header. Replays return the original result; concurrent duplicates are rejected by a Redis distributed lock; the database unique constraint is the final safety net.
- Outgoing transfers are screened by fraud rules. Triggered rules create `FraudAlert` records, and HIGH-severity alerts mark the transaction `FLAGGED` for manual review.
- Admins get an audit log, a fraud review queue, a user/account overview, and can fund customer accounts from the treasury.
- A personal finance layer derives monthly income/spending, category budgets and savings goals from the ledger, with transaction categories and a recurring flag as planning metadata.
- **Her Financial Journey** adds a gamified daily personal-finance quiz with XP, levels and streaks (one attempt per UTC day).

---

## Why VaultCore

- **Transactional integrity by construction.** Every transfer runs in one `@Transactional` unit — account row locks, balance checks, fraud screening and ledger postings either all commit or all roll back. Balances are derived from immutable `ledger_entries` (`SUM(credits) - SUM(debits)`), so there is no mutable balance column that can drift out of sync.
- **Double-spend protection under concurrency.** The same `Idempotency-Key` is serialised by a Redis `SET NX PX` lock, replayed from the database when already processed, and guarded by a unique constraint as the final safety net. Different keys that touch the same accounts are serialised by ordered `SELECT ... FOR UPDATE` row locks, and the source balance is re-checked while those locks are held.
- **Standardized exception handling.** A small `ApiException` hierarchy (`BadRequestException`, `NotFoundException`, `ConflictException`, `InsufficientFundsException`, `ServiceUnavailableException`) is translated by a single `@RestControllerAdvice` into consistent JSON (`error`, `status`, `timestamp`), with field-level validation errors and explicit 409/422/503 semantics.
- **Financial empowerment on the same ledger.** Monthly cash flow, category budgets and savings goals are computed from immutable postings; internal transfers net out so reports reflect real external money movement. A daily quiz adds a light gamified layer for financial literacy.

---

## Architecture

```
                        ┌────────────────────────────┐
                        │   React + Vite frontend    │
                        │  (nginx in Docker, :3000)  │
                        └─────────────┬──────────────┘
                                      │ HTTPS/JSON (/api)
                                      ▼
┌──────────────────────────────────────────────────────────────────────┐
│                     Spring Boot 3 · Java 21 · :8080                  │
│                                                                      │
│  JwtAuthenticationFilter → SecurityConfig (RBAC: CUSTOMER / ADMIN)   │
│                                                                      │
│  AuthController   AccountController   TransferController             │
│  TransactionController  PersonalFinanceController  BudgetController  │
│  SavingsGoalController  JourneyController  AdminController           │
│         │                │                    │                      │
│         ▼                ▼                    ▼                      │
│  AuthService     AccountService      TransferService ──► Redis lock  │
│                                       (idempotency)      (SET NX PX) │
│                                            │                         │
│                                            ▼                         │
│                                   TransferProcessor  (@Transactional)│
│                                    ├─ SELECT ... FOR UPDATE accounts │
│                                    ├─ balance = SUM(ledger_entries)  │
│                                    ├─ FraudDetectionService          │
│                                    └─ LedgerService (double-entry)   │
│                                                                      │
│  AccountCacheService (Redis cache-aside, 30s TTL, graceful fallback) │
└───────────────┬───────────────────────────────────┬──────────────────┘
                │ Flyway migrations + JPA           │ StringRedisTemplate
                ▼                                   ▼
        ┌─────────────────┐                 ┌─────────────────┐
        │  PostgreSQL 16  │                 │    Redis 7      │
        │ users, accounts │                 │ balance cache,  │
        │ ledger_*        │                 │ transfer locks  │
        │ fraud_alerts    │                 └─────────────────┘
        │ audit_logs      │
        └─────────────────┘
```

### Transfer flow (single DB transaction)

1. `Idempotency-Key` is checked against `ledger_transactions.idempotency_key`. If it exists for the same user, the original transaction is returned with `replayed: true`.
2. A Redis lock `vaultcore:lock:transfer:{key}` (SET NX PX + Lua compare-and-delete) serialises concurrent attempts with the same key.
3. Both account rows are locked with `SELECT ... FOR UPDATE` in deterministic UUID order to avoid deadlocks.
4. The source balance is computed from ledger entries; insufficient funds → HTTP 422, nothing written.
5. Fraud rules run. HIGH severity → transaction status `FLAGGED` and alerts are persisted.
6. `LedgerService` posts `DEBIT source` + `CREDIT destination` after verifying that the postings balance per currency.
7. Commit; Redis account cache entries for both owners are evicted.

### Concurrency and double-spend behaviour

| Scenario | What VaultCore does |
| --- | --- |
| Two requests with the same `Idempotency-Key` | One acquires the Redis lock and processes; the other receives `409` while it is in flight, or a replay of the committed transaction if it has already completed. |
| Two different keys from the same source account | Ordered pessimistic row locks serialise the transfers; the second balance check runs after the first debit and fails with `422` if funds are insufficient. |
| Redis unavailable | Transfers fail closed with `503` rather than risk an unprotected double spend. |
| Duplicate key inserted after a race | The unique database constraint on `ledger_transactions.idempotency_key` rejects the duplicate and the request maps to `409`. |

---

## Key Engineering Features

| Feature | How it is implemented |
| --- | --- |
| **Double-entry ledger** | `LedgerTransaction` + `LedgerEntry` (`DEBIT` / `CREDIT`). `LedgerService` rejects any unbalanced posting set. Balances are `SUM(credits) - SUM(debits)` per account (`LedgerEntryRepository.sumBalance`). |
| **ACID atomicity** | The whole transfer (locks, checks, postings, alerts) runs in one `@Transactional` unit (`TransferProcessor.process`); any exception rolls back everything. |
| **Idempotency** | Required `Idempotency-Key` header, unique DB constraint on `ledger_transactions.idempotency_key`, replay path that returns the original transaction, and conflict handling when a key is reused by another user/request type. |
| **Distributed locking** | `RedisLockService` — `SET key token NX PX ttl`, released via a Lua script that only deletes when the token matches. Fails closed with HTTP 503 if Redis is unavailable. |
| **Pessimistic concurrency control** | Ordered `PESSIMISTIC_WRITE` row locks on both accounts prevent race conditions and deadlocks. Treasury funding locks the same way. |
| **Fraud detection** | Configurable rules: `LARGE_AMOUNT` (HIGH), `HIGH_VELOCITY` (MEDIUM), `NEW_ACCOUNT_LARGE_TRANSFER` (HIGH). Alerts are stored, surfaced in the transfer response, and queued for admin review. |
| **Audit trail** | `audit_logs` records registrations, logins, account creation, every ledger posting, fraud alerts and alert status changes. Exposed to admins via `/api/admin/audit-logs`. |
| **RBAC** | Stateless JWT (HS256, JJWT 0.12). `/api/admin/**` requires `ROLE_ADMIN`; ownership checks on accounts and transactions. |
| **Redis caching** | Account summaries cached as JSON with a 30 s TTL (cache-aside). Redis failures degrade gracefully to DB reads for the cache; eviction happens after transfers/funding/new accounts. |
| **Personal finance insights** | `PersonalFinanceService` derives monthly income, expenses, net savings and a spending breakdown from ledger entries for the selected currency, excluding internal transfers by netting postings per transaction. |
| **Budgets & savings goals** | `budgets` and `savings_goals` tables (Flyway `V2__personal_finance.sql`) store planning metadata with per-category limits and monthly contribution calculations; no balances are mutated. |
| **Transaction metadata** | `LedgerTransaction.category` and `recurring` are editable via `PATCH /api/transactions/{id}`; transfers accept optional `category`/`recurring` fields without changing ledger semantics. |
| **Her Financial Journey** | `JourneyService` awards 10 XP per correct daily quiz, levels every 100 XP, tracks streaks, and enforces one attempt per UTC day using a static curated question bank. |
| **Schema management** | Flyway `V1__init.sql` + `V2__personal_finance.sql`; Hibernate runs with `ddl-auto: validate`. |
| **Security hygiene** | Passwords hashed with BCrypt; no secrets in the repo (`.env` git-ignored, `.env.example` documented); JWT secret must be ≥ 32 bytes or startup fails fast. |

---

## Tech Stack

**Frontend:** React 18, Vite 6, React Router 6, Axios, plain CSS (no UI kit) — served by nginx in Docker with `/api` reverse proxy.
**Backend:** Java 21, Spring Boot 3.4 (Web, Security, Data JPA, Validation, Data Redis, Actuator), JJWT 0.12, Flyway, Maven.
**Data:** PostgreSQL 16, Redis 7.
**Infra:** Docker multi-stage builds, Docker Compose.

---

## Project Structure

```
vaultcore-banking-system/
├── backend/
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/
│       ├── main/java/com/vaultcore/banking/
│       │   ├── config/        SecurityConfig, AdminBootstrap
│       │   ├── domain/        User, Account, LedgerTransaction, LedgerEntry, FraudAlert, AuditLog, Budget, SavingsGoal, UserProgress, enums
│       │   ├── dto/           request/response records with Bean Validation
│       │   ├── exception/     ApiException hierarchy + GlobalExceptionHandler
│       │   ├── repository/    Spring Data JPA repositories
│       │   ├── security/      JwtService, JwtAuthenticationFilter, AuthUser, AppUserDetailsService
│       │   ├── service/       Auth, Account, Transfer, Ledger, FraudDetection, Audit, RedisLock, AccountCache, Admin, PersonalFinance, Budget, SavingsGoal, Journey
│       │   └── web/           REST controllers
│       ├── main/resources/    application.yml, db/migration/V1__init.sql, V2__personal_finance.sql
│       └── test/java/         FraudDetectionServiceTest, BudgetServiceTest, PersonalFinanceServiceTest, SavingsGoalServiceTest, JourneyServiceTest
├── frontend/
│   ├── Dockerfile, nginx.conf, vite.config.js, index.html
│   └── src/
│       ├── api/               axios client with JWT interceptor
│       ├── auth/              AuthContext
│       ├── components/        Layout, ProtectedRoute, StatusBadge, FinanceOverview, BudgetPanel, SavingsGoalsPanel, ProgressBar
│       ├── lib/               formatting and finance helpers
│       └── pages/             Login, Register, Accounts, Transfer, Transactions, PersonalFinance, HerFinancialJourney, Admin
├── docker-compose.yml
├── .env.example
└── .gitignore
```

---

## Local Setup

### Prerequisites

- Java 21, Maven 3.9+
- Node.js 20+ and npm
- PostgreSQL 16 and Redis 7 (or just Docker for the infrastructure)

### 1. Configure environment

```bash
cp .env.example .env
# edit .env: set POSTGRES_PASSWORD and a strong JWT_SECRET, e.g.
#   openssl rand -base64 48
```

When running the backend on your host (outside Docker), also export the local datasource variables, e.g.:

```bash
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/vaultcore
export SPRING_DATASOURCE_USERNAME=vaultcore
export SPRING_DATASOURCE_PASSWORD=<same as POSTGRES_PASSWORD>
export SPRING_DATA_REDIS_HOST=localhost
export JWT_SECRET=<same as in .env>
```

(On Windows PowerShell use `$env:NAME="value"`; variables can also come from your IDE run configuration.)

### 2. Start infrastructure

```bash
docker compose up -d postgres redis
```

### 3. Run the backend

```bash
cd backend
mvn spring-boot:run
# Flyway applies V1__init.sql and V2__personal_finance.sql on startup; API on http://localhost:8080
```

Run the unit test with `mvn test`.

### 4. Run the frontend

```bash
cd frontend
npm install
npm run dev
# http://localhost:5173 — Vite proxies /api to http://localhost:8080
```

### 5. Try it out

1. Register at `/register` — you receive a **Primary Checking** account with a $1,000 demo welcome credit.
2. Open a second account on the Accounts page and copy its **Account ID**.
3. Send a transfer to that ID. Try:
   - sending `10000.00` → both `LARGE_AMOUNT` and `NEW_ACCOUNT_LARGE_TRANSFER` alerts are returned and the transaction is `FLAGGED`;
   - sending more than your balance → HTTP 422 with no ledger changes.
4. To use the admin console, set `ADMIN_EMAIL` and `ADMIN_PASSWORD` in `.env` before starting the backend, log in as that admin, and open **Admin** (audit log, fraud alerts, funding accounts, users).
5. Open **Personal Finance** to review monthly cash flow, set category budgets, create savings goals, and preview monthly savings plans. Categorize transfers and edit transaction metadata from **Transactions**.
6. Open **Her Journey** for the daily personal-finance quiz; each correct answer awards 10 XP and builds a streak.
7. To verify idempotency from the command line:

```bash
curl -X POST http://localhost:8080/api/transfers \
  -H "Authorization: Bearer <JWT>" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-transfer-001" \
  -d '{"sourceAccountId":"<uuid>","destinationAccountId":"<uuid>","amount":25.00,"description":"Idempotency demo"}'
# Repeat the exact call: same transactionId/reference is returned with "replayed": true
```

---

## Docker Run (everything)

```bash
cp .env.example .env    # set POSTGRES_PASSWORD and JWT_SECRET
docker compose up --build
```

| Service | URL |
| --- | --- |
| Frontend (nginx → backend proxy) | http://localhost:3000 |
| Backend API | http://localhost:8080 |
| Health check | http://localhost:8080/actuator/health |
| PostgreSQL | localhost:5432 |
| Redis | localhost:6379 |

Stop with `docker compose down` (add `-v` to remove volumes).

---

## API Reference (summary)

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | public | Register; creates the default checking account + welcome credit |
| POST | `/api/auth/login` | public | Returns JWT + user |
| GET | `/api/auth/me` | user | Current user |
| GET | `/api/accounts` | user | Accounts with ledger-derived balances (Redis cached) |
| POST | `/api/accounts` | user | Open an additional checking/savings account |
| GET | `/api/accounts/{id}` | owner/admin | Account details |
| GET | `/api/accounts/{id}/transactions` | owner/admin | Account transaction history |
| GET | `/api/transactions?limit=50` | user | Transaction history across the user's accounts |
| PATCH | `/api/transactions/{id}` | owner | Update transaction `category` / `recurring` metadata |
| POST | `/api/transfers` | user + `Idempotency-Key` | Atomic, idempotent double-entry transfer |
| GET | `/api/personal-finance/dashboard?month=YYYY-MM&currency=USD` | user | Monthly income, expenses, net savings and spending breakdown |
| GET / POST | `/api/budgets` | user | List or create category budgets |
| PUT / DELETE | `/api/budgets/{id}` | owner | Update or delete a budget |
| GET / POST | `/api/savings-goals` | user | List or create savings goals |
| GET | `/api/savings-goals/calculator` | user | Preview the monthly amount needed for a target |
| PUT / DELETE | `/api/savings-goals/{id}` | owner | Update or delete a savings goal |
| GET | `/api/journey/overview` | user | XP, level, streak and today's quiz |
| POST | `/api/journey/quiz` | user | Submit today's answer (one attempt per UTC day) |
| GET | `/api/admin/audit-logs?limit=100` | admin | Audit trail |
| GET | `/api/admin/fraud-alerts` | admin | Fraud alerts |
| PATCH | `/api/admin/fraud-alerts/{id}` | admin | Set status `OPEN` / `REVIEWED` / `DISMISSED` |
| GET | `/api/admin/users` | admin | Users |
| GET | `/api/admin/accounts` | admin | All accounts |
| POST | `/api/admin/accounts/{id}/fund` | admin | Treasury → customer account funding |

Error responses are JSON: `{ "error": "...", "status": 422, "timestamp": "..." }` (validation errors add `fieldErrors`).

---

## Configuration Reference

All configuration is environment-driven (see `.env.example`).

| Variable | Required | Default | Purpose |
| --- | --- | --- | --- |
| `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` | yes (password) | `vaultcore` / `vaultcore` / — | Database credentials |
| `JWT_SECRET` | yes | — | HS256 key, at least 32 bytes |
| `JWT_EXPIRATION_MS` | no | `3600000` | Token lifetime |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | no | blank | Bootstrap an admin user on startup |
| `WELCOME_CREDIT` | no | `1000.00` | Demo credit for new customers (0 disables) |
| `CORS_ALLOWED_ORIGINS` | no | `http://localhost:5173` | Comma-separated allowed origins (compose default adds `:3000`) |
| `FRAUD_LARGE_AMOUNT_THRESHOLD` | no | `10000.00` | `LARGE_AMOUNT` rule threshold |
| `FRAUD_VELOCITY_MAX_TRANSFERS` / `FRAUD_VELOCITY_WINDOW_MINUTES` | no | `5` / `10` | `HIGH_VELOCITY` rule |
| `FRAUD_NEW_ACCOUNT_AGE_HOURS` / `FRAUD_NEW_ACCOUNT_LARGE_THRESHOLD` | no | `24` / `5000.00` | `NEW_ACCOUNT_LARGE_TRANSFER` rule |
| `SPRING_DATASOURCE_URL` / `SPRING_DATA_REDIS_HOST` | host runs | local defaults | Local (non-Docker) overrides |
| `VITE_API_URL` | no | `/api` | Frontend API base URL |

---

## Project Status / Roadmap

### Completed (this scaffold)

- [x] Spring Boot 3 / Java 21 backend, Flyway schema, JPA entities and repositories
- [x] JWT authentication (register, login, me) with BCrypt and role-based access control
- [x] Multiple accounts per user with ledger-derived, Redis-cached balances
- [x] Double-entry ledger with balance verification before every posting
- [x] Atomic transfers with pessimistic locking, `Idempotency-Key` replay protection and double-spend prevention
- [x] Redis distributed lock for concurrent duplicate transfers
- [x] Rule-based fraud detection with persisted alerts and FLAGGED transactions
- [x] Transaction history with full debit/credit postings
- [x] Admin audit log, fraud alert review, user/account overview, treasury funding
- [x] React + Vite frontend covering auth, accounts, transfers, history and admin
- [x] Phase 1 personal finance: monthly dashboard, category budgets, savings goals and calculator, transaction category/recurring metadata
- [x] Her Financial Journey: daily personal-finance quiz with XP, levels and streaks, limited to one attempt per UTC day
- [x] Docker Compose stack (PostgreSQL, Redis, backend, nginx-served frontend) and `.env.example`
- [x] Unit tests for fraud rules, personal finance aggregation, budgets, savings plans and journey/quiz logic
- [x] Frontend production build verified (`npm run build` with Vite 6)
- [ ] **Not verified in this environment:** Docker image builds and a live end-to-end run have not been executed here. Verified locally: `mvn package` (all unit tests pass) and `npm run build`.

### Planned / Next

- [ ] Integration tests with Testcontainers (PostgreSQL + Redis) covering concurrent duplicate transfers and rollback behaviour
- [ ] Refresh tokens, token revocation and logout-everywhere
- [ ] Account freeze/close, transfer limits per account tier, scheduled/recurring transfer execution (Phase 1 stores `recurring` as metadata only)
- [ ] Transaction reversal/chargeback flow (compensating ledger transaction)
- [ ] Fraud rule administration UI and richer rules (device/location anomalies, velocity per destination)
- [ ] Admin authentication hardening (MFA), audit log export (CSV), pagination/filtering
- [ ] Redis-backed rate limiting on login and transfer endpoints
- [ ] OpenAPI/Swagger documentation
- [ ] Beneficiary directory so customers can pick recipients by email/account number instead of pasting account IDs
- [ ] Observability: Micrometer metrics, structured logs, Grafana dashboards
