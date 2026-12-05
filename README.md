# LifeLedger

A digital product passport for laptops and desktops. Every device gets a public passport (reachable by QR code) that records its verified service history, warranties and owners. Buyers of second-hand devices can see what really happened to the machine before they pay.

- **Sellers** register products, share full history with a prospective buyer, and transfer ownership.
- **Approved repair shops** add service records (repairs, maintenance, inspections) with the parts used.
- **Buyers** view the full history of a device shared with them and accept transfers.
- **Admins** approve repair shops, manage users and read the audit log.
- **Anyone** can scan a device's QR code and see its public passport without an account.

| | |
|---|---|
| **Website (Render)** | https://lifeledger-6koc.onrender.com (API docs: https://lifeledger-6koc.onrender.com/swagger-ui/index.html) |
| **Website (Railway, second platform)** | https://lifeledger-production.up.railway.app (API docs: https://lifeledger-production.up.railway.app/swagger-ui/index.html) |
| **Repository** | https://github.com/shajid-60/LifeLedger |
| **Team** | Shahriar Abdullah (M1), Ariful Islam Sheikh (M2), Majharul Shajid (M3) |

The free Render plan sleeps after 15 minutes without traffic; the first request then takes 1-2 minutes. The Railway instance stays awake. The two deployments have separate databases. Each address opens the [website](#website); the REST API is under `/api/v1`.

## Project requirements

| Requirement (CSE 3220) | Where it is met |
|---|---|
| Registration, login/logout, BCrypt, roles ADMIN / SELLER / BUYER | `auth`, `user` packages; [M1](#m1-identity-and-security) |
| Role-based access, URL and method level | `SecurityConfig` URL rules + `@PreAuthorize`; `MethodSecurityTest`, `SecurityRulesTest` |
| REST API: ≥5 controllers, CRUD on ≥3 entities, status codes, global exception handling | 13 controllers, 51 endpoints; CRUD on Product, Warranty, ServiceRecord, RepairShop; `GlobalExceptionHandler` returns RFC 7807 ProblemDetail |
| PostgreSQL, ≥6 tables, 1:M / M:1 / M:M, JPA | 15 tables, Flyway; [ER diagram](#er-diagram) |
| ≥20 unit tests (service layer) and ≥10 integration tests (controller layer), run in CI | 334 tests: Mockito service tests (`AuthServiceTest`, `UserServiceTest`, `AdminUserServiceTest`, `AuditQueryServiceTest`, `ProductServiceTest`, `AccessGrantServiceTest`, `PassportServiceTest`, `WarrantyServiceTest`, `RepairShopServiceTest`, `ServiceRecordServiceTest`, `OwnershipTransferServiceTest`, …) and MockMvc + Testcontainers API tests; 96% instruction coverage (JaCoCo) |
| Dockerfile + docker-compose, env vars, `docker compose up --build` | [Quick start](#quick-start); no credentials in the code |
| `main` protected, `develop`, feature branches, PR with ≥1 approval | [Team workflow](#team-workflow), [CI/CD pipeline](#cicd-pipeline) |
| GitHub Actions: build, test, deploy to Render from `main` | `.github/workflows/ci-cd.yml`; [CI/CD pipeline](#cicd-pipeline) |
| Deployed on Render, publicly accessible | link above; [Deployment](#deployment-render) |
| Design patterns | [Design patterns](#design-patterns) |
| Bonus: Actuator, Prometheus, Grafana dashboard | [Monitoring](#monitoring-bonus) |
| Bonus: deployed on a second platform | Railway, link above; [Deployment on Railway](#deployment-on-railway-bonus) |
| Extra: a website for every role | [Website](#website): visitors, sellers, buyers, repair shops and admins use the whole system from the browser |

## Tech stack

| Area | Choice |
|---|---|
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Security, Validation, Actuator) |
| Database | PostgreSQL 16, schema managed by Flyway |
| Website | HTML, CSS and JavaScript modules served by Spring Boot from `src/main/resources/static`; no framework, no build step |
| API docs | springdoc-openapi (Swagger UI) |
| Mapping | MapStruct, Lombok |
| Tests | JUnit 5, Mockito, Spring MockMvc, Testcontainers (real PostgreSQL), JaCoCo coverage |
| Delivery | Docker, docker compose, GitHub Actions CI, Render, Railway |
| Monitoring (bonus) | Micrometer, Prometheus, Grafana |

## Quick start

You need Docker Desktop. Java is only needed to run tests or the app outside Docker.

```bash
cp .env.example .env          # Windows: copy .env.example .env, then edit the values
docker compose up --build
```

- Website: http://localhost:8080 (or the `APP_PORT` you set in `.env`); log in with a [demo account](#demo-accounts)
- Swagger UI: http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health

The `dev` profile loads demo data (see [Demo accounts](#demo-accounts)).

Run without Docker for the app (PostgreSQL still from compose):

```bash
docker compose up -d db
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

## Running the tests

```bash
./mvnw verify
```

This runs all 334 tests: unit tests of the services (JUnit 5 + Mockito, no database) and integration tests of the controllers (MockMvc through the real security chain, against a throwaway PostgreSQL 16 container from Testcontainers), so Docker must be running. The coverage report is written to `target/site/jacoco/index.html`. CI runs the same command on every pull request.

New integration tests should extend `com.lifeledger.support.AbstractIntegrationTest`. It provides MockMvc with the real security chain, `as(user)` to log a request in, and `data.*` helpers that insert users, products, shops, grants, warranties and parts with unique values.

## Demo accounts

Loaded by `src/main/resources/db/seed/R__m3_demo_seed.sql` in the `dev` profile only. Every password is **`Demo@1234`**.

| Email | Role | What's prepared |
|---|---|---|
| admin@lifeledger.dev | ADMIN | Approved "FixIt Khulna"; "QuickFix Dhaka" is waiting in the review queue |
| seller@lifeledger.dev | SELLER | Owns Dell XPS 13 (`LLDEMO0001`) and HP Pro Tower (`LLDEMO0002`) |
| buyer@lifeledger.dev | BUYER | Has a 30-day share grant on the laptop and a pending incoming transfer for the desktop |
| shop@lifeledger.dev | REPAIR_SHOP | Manages FixIt Khulna (APPROVED), which made 3 laptop records (1 voided) |
| shop2@lifeledger.dev | BUYER | Applied for QuickFix Dhaka (PENDING) |

To load the demo data in another environment, set `SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/seed`.

### Trying the API

1. `POST /api/v1/auth/login` with `{"email": "seller@lifeledger.dev", "password": "Demo@1234"}`.
2. Copy `accessToken` from the response.
3. In Swagger UI click **Authorize** and paste the token, or send `Authorization: Bearer <accessToken>`.

## Website

The same Spring Boot app serves a website at `/`, so both deployments have it with no extra hosting. It is plain HTML, CSS and JavaScript modules in `src/main/resources/static` that call the REST API with the user's JWT; there is no framework and no build step, so CI and Docker are unchanged.

| Who | What they can do in the browser |
|---|---|
| Anyone | Read about LifeLedger, check a device passport by code or QR scan (`/passport/{code}`), browse approved repair shops, create an account |
| Seller | Register products (the category's rules are checked), print the QR code, add and edit warranties, share the full history with a buyer, start, cancel and complete ownership transfers, delete or archive a product |
| Buyer | See full histories shared with them, accept or reject transfers, manage devices they now own |
| Repair shop | Apply as a shop; once approved, find a device by its passport code, add a service record with parts, edit it for 24 hours, void it with a reason, keep the parts catalogue |
| Admin | Approve, reject or suspend repair shops, enable or disable users and change their roles, read and filter the audit log, void service records |
| Everyone logged in | A dashboard with what needs their attention, and a profile page to change their name and password |

How it works: one page (`index.html`) with `#/...` routes; product QR codes point to `/passport/{code}`, which serves the same page. The token is kept in the browser's local storage and sent as `Authorization: Bearer`; a 401 ends the session. Every value from the API is HTML-escaped before it is shown. Two small API additions came with it: `GET /api/v1/service-records` (a shop's own records) and `productId` on the public passport, so a shop that scans a QR code can add a record.

## Architecture

A layered monolith, packaged by feature: controller → service → repository, DTOs at the edge, and entities never leave the service layer. More detail (layers inside a package, request flow) is in [docs/architecture.md](docs/architecture.md), use cases are in [docs/use-case.md](docs/use-case.md), and the full REST API with request and response examples is in [docs/api-contract.md](docs/api-contract.md).

### Architecture diagram

```mermaid
flowchart TB
    browser["Browser: LifeLedger website, Swagger UI, Postman<br/>(phone camera opens /passport/{code} via QR)"]

    subgraph container["Spring Boot container (Docker) — website + /api/v1 + Swagger UI"]
        direction TB
        security["Security filter chain<br/>JwtAuthenticationFilter · URL rules · @PreAuthorize · owner checks"]

        subgraph modules[" "]
            direction LR
            m1["M1 · Identity & Admin<br/>Auth, RepairShop, Admin<br/>Audit event listener<br/>6 tables"]
            m2["M2 · Product & Passport<br/>Category, Product, Warranty<br/>Passport, QR, Strategy<br/>4 tables"]
            m3["M3 · Service & Ownership<br/>ServiceRecord, Part<br/>Ownership, State pattern<br/>5 tables"]
        end

        common["Common: GlobalExceptionHandler · ProblemDetail · BaseEntity · DTO mappers · Actuator"]

        security --> m1 & m2 & m3
        m1 & m2 & m3 --- common
    end

    db[("PostgreSQL 16<br/>15 tables, Flyway-managed")]
    mon["Prometheus + Grafana<br/>(bonus, monitoring profile)"]
    ci["GitHub Actions → Render<br/>deploys main only after green tests"]

    browser -- "HTTPS, JSON, JWT bearer token" --> security
    container -- "JPA, Flyway" --> db
    mon -- "scrapes /actuator/prometheus" --> container
    ci -- "tests, then deploys" --> container
```

### ER diagram

15 tables in PostgreSQL, created by Flyway (`src/main/resources/db/migration`). Relationships: 1:M (`products` → `warranties`, `service_records`), M:1 (`products` → `product_categories`), M:M (`users` ↔ `roles` through `user_roles`, `service_records` ↔ `parts` through `service_record_parts`, `products` ↔ `users` through `product_access_grants`), and 1:1 (`users` → `repair_shops`). Column notes are in [docs/erd.md](docs/erd.md).

```mermaid
erDiagram
    users ||--o{ user_roles : has
    roles ||--o{ user_roles : grants
    users ||--o| repair_shops : manages
    users ||--o{ repair_shops : approves
    users ||--o{ audit_events : performs

    product_categories ||--o{ products : classifies
    users ||--o{ products : "currently owns"
    products ||--o{ warranties : covers
    products ||--o{ product_access_grants : "shared via"
    users ||--o{ product_access_grants : receives

    products ||--o{ service_records : "serviced in"
    repair_shops ||--o{ service_records : performs
    service_records ||--o{ service_record_parts : uses
    parts ||--o{ service_record_parts : "used in"

    products ||--o{ ownership_transfers : "transferred by"
    users ||--o{ ownership_transfers : sends
    users ||--o{ ownership_transfers : receives
    products ||--o{ ownership_history : "owned in"
    users ||--o{ ownership_history : "owned by"

    users {
        bigint id PK
        varchar name
        varchar email UK
        varchar password_hash "BCrypt"
        boolean enabled
        timestamptz created_at
        timestamptz updated_at
        varchar created_by
    }
    roles {
        bigint id PK
        varchar name UK "ADMIN SELLER BUYER REPAIR_SHOP"
    }
    user_roles {
        bigint user_id PK,FK
        bigint role_id PK,FK
    }
    repair_shops {
        bigint id PK
        bigint manager_id FK,UK "1:1 users"
        varchar name
        varchar address
        varchar licence_no UK
        varchar status "PENDING APPROVED REJECTED SUSPENDED"
        bigint approved_by FK "users"
        timestamptz approved_at
        timestamptz created_at
        timestamptz updated_at
        varchar created_by
    }
    revoked_tokens {
        bigint id PK
        varchar jti UK
        timestamptz expires_at "purged by scheduled job"
        timestamptz revoked_at
    }
    audit_events {
        bigint id PK
        bigint actor_id FK "users, nullable for system"
        varchar action
        varchar entity_type
        bigint entity_id
        jsonb details
        timestamptz occurred_at "insert-only table"
    }
    product_categories {
        bigint id PK
        varchar code UK "LAPTOP DESKTOP"
        varchar name
        varchar validation_strategy "Strategy bean key"
    }
    products {
        bigint id PK
        varchar public_code UK "random, used in QR"
        varchar serial_number "private"
        varchar brand
        varchar model
        date purchase_date
        varchar status "ACTIVE ARCHIVED"
        bigint owner_id FK "users"
        bigint category_id FK
        timestamptz created_at
        timestamptz updated_at
        varchar created_by
    }
    warranties {
        bigint id PK
        bigint product_id FK
        varchar provider
        date start_date
        date end_date "must be after start_date"
        text terms
        timestamptz created_at
        timestamptz updated_at
        varchar created_by
    }
    product_access_grants {
        bigint id PK
        bigint product_id FK
        bigint grantee_id FK "users, must be BUYER"
        timestamptz expires_at
        timestamptz revoked_at
        timestamptz created_at
        timestamptz updated_at
        varchar created_by
    }
    service_records {
        bigint id PK
        bigint product_id FK
        bigint repair_shop_id FK
        date service_date
        varchar service_type "REPAIR MAINTENANCE INSPECTION"
        text description
        numeric cost "10,2"
        varchar evidence_url "URL, no uploads"
        boolean voided
        varchar void_reason
        timestamptz voided_at
        timestamptz created_at "edit window = created_at + 24h"
        timestamptz updated_at
        varchar created_by
    }
    parts {
        bigint id PK
        varchar name
        varchar part_number UK
        varchar kind
        timestamptz created_at
        timestamptz updated_at
        varchar created_by
    }
    service_record_parts {
        bigint service_record_id PK,FK
        bigint part_id PK,FK
        int quantity "greater than 0"
        boolean is_genuine
    }
    ownership_transfers {
        bigint id PK
        bigint product_id FK
        bigint from_user_id FK "sender"
        bigint to_user_id FK "recipient"
        varchar status "PENDING ACCEPTED COMPLETED REJECTED CANCELLED"
        timestamptz accepted_at
        timestamptz completed_at
        timestamptz closed_at "rejected or cancelled"
        timestamptz created_at
        timestamptz updated_at
        varchar created_by
    }
    ownership_history {
        bigint id PK
        bigint product_id FK
        bigint owner_id FK "users"
        timestamptz owned_from
        timestamptz owned_to "null = current owner"
        timestamptz created_at
        timestamptz updated_at
        varchar created_by
    }
```

| Module | Owner | Packages |
|---|---|---|
| M1 Identity, access & admin | Shahriar Abdullah | `auth`, `user`, `repairshop`, `admin`, `audit`, `common` |
| M2 Product & passport | Ariful Islam Sheikh | `product`, `warranty`, `passport` |
| M3 Service history & ownership | Majharul Shajid | `servicerecord`, `ownership`, `lookup` |

### Design patterns

| Pattern | Where | Why |
|---|---|---|
| **Strategy** | `product.validation`: `LaptopValidationStrategy`, `DesktopValidationStrategy`, picked by `ProductValidator` | Each category has its own rules. `product_categories.validation_strategy` names the bean, so a new category needs only a row plus a class, with no `if (category == ...)` chains. |
| **State** | `ownership.domain`: `PendingState`, `AcceptedState`, ... behind `TransferState` | Each transfer status decides which actions it allows. An invalid action is a 409 from one place. |
| **Singleton** | Each `TransferState` class has one shared `INSTANCE` with a private constructor, and Spring beans are singletons by default | State objects hold no data, so every transfer shares the same five objects. Services are stateless, so one instance per application is enough. |
| **Factory** | `ownership.service.TimelineEventFactory` | One creation method per timeline source (registration, service, transfer, warranty). It owns the titles and the date rule, and `TimelineService` just collects and sorts. |
| **Proxy** | `passport.service.CachingQrCodeGenerator` in front of `ZxingQrCodeGenerator` (both implement `QrCodeGenerator`) | A caching proxy. A product's QR never changes, so the proxy keeps the 256 most recently used PNGs and only calls ZXing on a miss. Callers can't tell the difference. |
| **Observer** | `AuditableEvent` published by services, stored by `AuditEventListener`; `ProductRegisteredEvent` → `InitialOwnerListener` | Modules react to each other's changes without depending on each other. |
| **Chain of Responsibility** | Spring Security filter chain with `JwtAuthenticationFilter` | Each filter handles one concern and passes the request on. |
| **Adapter** | `lookup`: `ProductDirectoryAdapter`, `UserDirectoryAdapter`, ... | M3 codes against small interfaces; adapters translate them to M1/M2 services. |
| **Repository, DTO, Builder** | Spring Data repositories; request/response records; `Jwts.builder()`, `UriComponentsBuilder` | Persistence stays out of services, entities never leave the service layer, and complex objects are built step by step. |

`DesignPatternWiringTest`, `TransferStateSingletonTest`, `TimelineEventFactoryTest` and `CachingQrCodeGeneratorTest` check the patterns.

## M1: identity and security

### Endpoints (`/api/v1`)

| Method and path | Who |
|---|---|
| `POST /auth/register` (body `name`, `email`, `password`, `role`: SELLER or BUYER) | Public |
| `POST /auth/login` → `accessToken` (JWT, 1 h) | Public |
| `POST /auth/logout` | Logged in: the token is revoked |
| `GET /auth/me`, `PUT /auth/me` (name; password with `currentPassword` + `newPassword`) | Logged in |
| `POST /repair-shops` (body `name`, `address`, `licenceNo`) | SELLER, BUYER: applies, status PENDING |
| `GET /repair-shops?search=`, `GET /repair-shops/{id}` | Public: approved shops only |
| `GET /repair-shops/me` | Your own shop and its status |
| `PUT /repair-shops/{id}` | The shop's manager (PENDING or APPROVED) |
| `DELETE /repair-shops/{id}` | ADMIN: suspends the shop and removes REPAIR_SHOP |
| `GET /admin/users?search=&role=&enabled=` | ADMIN |
| `PATCH /admin/users/{id}/status` (`{"enabled": false}`), `PUT /admin/users/{id}/roles` (`{"roles": [...]}`) | ADMIN |
| `GET /admin/repair-shops?status=PENDING` | ADMIN: review queue |
| `POST /admin/repair-shops/{id}/approve`, `POST /admin/repair-shops/{id}/reject` (optional `{"reason": ...}`) | ADMIN |
| `GET /admin/audit-events?actorId=&entityType=&entityId=&action=&from=&to=` | ADMIN |

### Security rules

- **Stateless JWT (HMAC-SHA, HS256 to HS512 depending on the secret length):** the token carries the user id, email, roles and a random `jti`. `JwtAuthenticationFilter`, one link in the security filter chain, checks the signature, expiry and the `revoked_tokens` list. It then re-reads the user, so a disabled account is locked out immediately and new roles (such as REPAIR_SHOP after approval) apply without logging in again.
- **Public:** the website's static files, register, login, `GET /categories`, `GET /passport/{code}` (not `/full`), `GET /repair-shops`, Swagger UI, `/actuator/health`, `/info` and `/prometheus`. Everything else needs a token.
- **Role-based access at three levels:** URL rules (`/api/v1/admin/**` is ADMIN only); method-level `@PreAuthorize` on role-specific endpoints (only a SELLER registers products, only REPAIR_SHOP adds service records, REPAIR_SHOP or ADMIN add parts, SELLER or BUYER apply for a shop, ADMIN suspends shops); and ownership rules (owner, approved shop, grant holder) in the services.
- 401 and 403 from the filter chain are ProblemDetail JSON, like every other error. Login says only "Invalid email or password", and an unknown email takes as long to reject as a wrong password.
- Passwords are BCrypt-hashed and need 8-72 characters with a letter and a digit. Emails are stored lower-case. Expired revoked-token rows are purged hourly.
- `JWT_SECRET` must be at least 32 characters. The app refuses to start otherwise.

### Repair shops, admin and audit

- **Shop life cycle:** PENDING → APPROVED (the manager gets REPAIR_SHOP) → SUSPENDED (the role is removed; an admin can approve again). PENDING → REJECTED, after which the applicant may apply again with new details. Any other step is **409**. Each user manages at most one shop, and licence numbers are unique (stored upper-case).
- Admins can't disable themselves or remove their own ADMIN role. Role changes never add or remove REPAIR_SHOP, because shop approval controls it.
- **Audit log (Observer pattern):** `AuditEventListener` stores every `AuditableEvent` published by M1, M2 and M3 in `audit_events`. It runs only after the change commits, so failed requests leave no row, and it writes in its own transaction.
- **First admin in production:** set `ADMIN_EMAIL` and `ADMIN_PASSWORD`. If no account with that email exists, it is created at startup with the ADMIN role. Locally, the demo seed already has admin@lifeledger.dev.

## M2: product and passport

### Endpoints (`/api/v1`)

| Method and path | Who |
|---|---|
| `GET /categories` | Public (LAPTOP, DESKTOP) |
| `POST /products` | SELLER: validated by the category's strategy, gets a random public code |
| `GET /products?search=&category=&status=` | Your own products, paged |
| `GET /products/{id}`, `PUT /products/{id}` | Owner, ADMIN |
| `DELETE /products/{id}` | Owner: deletes it if it has no history, otherwise archives it |
| `GET /products/{id}/qr?size=300` | Owner: PNG QR code of the public passport URL |
| `POST /products/{id}/warranties`, `PUT` / `DELETE /products/{id}/warranties/{wid}` | Owner |
| `GET /products/{id}/warranties` | Owner, share holder, ADMIN |
| `POST /products/{id}/access-grants` (body `{"granteeEmail": "...", "expiresAt": optional}`) | Owner, shares with a BUYER |
| `GET /products/{id}/access-grants`, `DELETE /products/{id}/access-grants/{grantId}` | Owner |
| `GET /passport/{publicCode}` | Public: model, category, verified service count and dates, labels; no serial, no owner |
| `GET /passport/{publicCode}/full` | Owner, BUYER with an active grant, ADMIN |

### Business rules

- **Strategy pattern:** `product_categories.validation_strategy` names a Spring bean (`laptopValidationStrategy`, `desktopValidationStrategy`). `ProductValidator` looks it up at runtime. Laptops need a 7-20 character serial number containing a digit, bought in 2000 or later. Desktops need 5-30 characters, bought in 1990 or later, and a self-built desktop (brand `Custom`) must have a `CB-` serial. A new category needs only a database row and a strategy bean.
- Serial numbers are stored in upper case and are unique per brand (409 on a duplicate). The public code is `LL` plus 10 Crockford Base32 characters.
- Archived products are read-only (409), and their passport stays visible with an `ARCHIVED` label.
- An access grant lasts 30 days by default and at most 365. A buyer can hold only one active grant per product, and every grant is revoked when ownership changes.
- Public passport labels: `VERIFIED_SERVICE_HISTORY` / `NO_SERVICE_HISTORY`, `HAS_VOIDED_RECORDS`, `UNDER_WARRANTY` / `WARRANTY_EXPIRED`, `ARCHIVED`.
- Registering a product publishes `ProductRegisteredEvent`. M3's listener opens the first `ownership_history` row in the same transaction. Every change publishes an `AuditableEvent`.
- `lifeledger.passport.base-url` (optional) sets the address the QR code points to, for example a frontend. When it's empty, the QR points to this API's `/api/v1/passport/{code}`.

## M3: service history and ownership

### Endpoints (`/api/v1`)

| Method and path | Who |
|---|---|
| `POST /products/{productId}/service-records` | Manager of an APPROVED repair shop |
| `GET /products/{productId}/service-records` | Owner, share holder, ADMIN |
| `GET /service-records/{id}` | Creating shop, owner, share holder, ADMIN |
| `PUT /service-records/{id}` | Creating shop, within 24 h |
| `DELETE /service-records/{id}` (body `{"reason": "..."}`) | Creating shop, ADMIN: voids the record, never deletes it |
| `GET /parts`, `POST /parts` | Anyone logged in / REPAIR_SHOP, ADMIN |
| `POST /ownership-transfers` | Current owner |
| `GET /ownership-transfers?direction=incoming\|outgoing`, `GET /ownership-transfers/{id}` | The parties |
| `POST /ownership-transfers/{id}/accept\|reject` | Recipient |
| `POST /ownership-transfers/{id}/cancel\|complete` | Sender |
| `GET /products/{id}/ownership-history` | Owner, share holder, ADMIN |
| `GET /products/{id}/timeline` | Owner, share holder, ADMIN |

### Business rules

- A service record needs an APPROVED shop and an ACTIVE product. Each part may be listed once, with a positive quantity.
- Records can't be deleted. Only the creating shop can edit one, within 24 hours, and only while it isn't voided. A voided record stays in the history with its reason.
- Every create, update, void and transfer step publishes an `AuditableEvent` for M1's audit log.
- A product can have only one open (PENDING or ACCEPTED) transfer. The service checks this and a partial unique index enforces it in the database.
- **Completing a transfer is one transaction**: the product's owner changes, all access grants are revoked, the old `ownership_history` row is closed and a new one opened, and the recipient gets the SELLER role.

### Transfer state machine (State pattern)

```
PENDING  --accept-->   ACCEPTED   --complete--> COMPLETED
PENDING  --reject-->   REJECTED
PENDING  --cancel-->   CANCELLED  <--cancel--   ACCEPTED
```

Each status is a `TransferState` object (`PendingState`, `AcceptedState`, ...). `OwnershipTransfer` hands every action to its current state. Any action that isn't allowed throws `InvalidStateTransitionException`, which becomes **409**, for example `"Cannot complete a transfer in state PENDING"`. `OwnershipTransferStateTest` checks all 20 (state, action) pairs.

### Integration points for M1 and M2

M3 reads data owned by M1 and M2 through small interfaces in `com.lifeledger.lookup`:

| M3 interface | Backed by |
|---|---|
| `ProductDirectory` (find, `hasActiveAccessGrant`, `changeOwner`, `revokeAllAccessGrants`) | M2: `ProductService`, `AccessGrantService` |
| `WarrantyDirectory` | M2: `WarrantyService` |
| `UserDirectory` | M1: `UserService` |
| `RepairShopDirectory` | M1: `RepairShopQueryService` (`RepairShopService`) |

M3 also offers:

- `OwnershipHistoryService.recordInitialOwner(productId, ownerId, since)`, called by a listener on M2's `ProductRegisteredEvent`.
- `ServiceRecordQueryService.summariesForProduct`, `countActive` and `hasHistory`, used by the public passport and by "archive instead of delete".

M2 and M3 read the caller from `CurrentUserProvider`, which returns the `AuthenticatedUser` that M1's JWT filter puts into the security context.

## CI/CD pipeline

`.github/workflows/ci-cd.yml` (GitHub Actions) has four jobs:

```mermaid
flowchart LR
    pr["Pull request to develop or main"] --> bt
    push["Push to develop or main<br/>(a merged PR)"] --> bt
    bt["build-test<br/>JDK 21 · ./mvnw verify<br/>unit + Testcontainers integration tests<br/>JaCoCo report uploaded"]
    pr --> db
    push --> db
    db["docker-build<br/>build the production image<br/>start it against PostgreSQL, check health, website, 401"]
    db -- "main only" --> dep
    bt -- "main only, tests green" --> dep["deploy<br/>POST to the Render deploy hook<br/>then wait for the restart and /actuator/health = UP"]
    dep --> render["Render web service<br/>(Docker image from this repo)"]
    dep --> smoke["smoke-test<br/>Render and Railway: health, website,<br/>public API 200, protected API 401"]
    bt -. "main, green: Railway 'Wait for CI'" .-> railway["Railway service (bonus)<br/>(same Dockerfile)"]
```

1. **build-test** runs on every pull request and on every push to `develop` and `main`. It builds the jar and runs every test, including the integration tests against a real PostgreSQL 16 in Testcontainers. The test and coverage reports are uploaded as an artifact. Branch protection makes this check required, so a PR can't be merged while it's red.
2. **deploy** runs only for a push to `main` (that is, a merged release PR) and only if `build-test` passed. It notes how long the running version has been up, calls Render's deploy hook (repository secret `RENDER_DEPLOY_HOOK_URL`), and Render builds the `Dockerfile` and replaces the running version. The job then waits until the app has **restarted on the new version** (its uptime on `/actuator/prometheus` drops) and `/actuator/health` reports `UP`; if Render's build fails, the old version keeps running and the job fails. The live check needs the repository variable `RENDER_APP_URL`. Render's own auto-deploy is off, so untested code never reaches production.
3. **docker-build** runs next to build-test on every pull request and push. It builds the production image from the `Dockerfile` and starts it with the `prod` profile against a fresh PostgreSQL 16 service, then checks that Flyway migrated, `/actuator/health` is UP, the website is served at `/` and the API answers 401 without a token. `deploy` needs both jobs, so a broken image never reaches Render.
4. **smoke-test** runs after `deploy` on `main`, once for each platform: it checks that Render and Railway are healthy, serve the website, answer the public API and reject the protected API without a token. The URLs come from the repository variables `RENDER_APP_URL` and `RAILWAY_APP_URL`, with the live addresses as defaults.
5. **Railway** (second platform, bonus) watches `main` through its GitHub integration and has **Wait for CI** on, so it deploys the same commit only after `build-test` has passed for it. See [Deployment on Railway](#deployment-on-railway-bonus).

**Dependency updates.** [Dependabot](.github/dependabot.yml) checks Maven dependencies, GitHub Actions and the Dockerfile base images every Monday and opens pull requests into `develop`. Minor and patch updates are grouped into one pull request per ecosystem, and Java major versions are held back. These pull requests run the same pipeline and need the same review as any other change.

**Branch protection.** `main` and `develop` are protected: no direct pushes, a pull request with at least one approval from another member, the `build-test` check must pass, and the rules apply to admins too. Work flows `feature/*` → `develop` (PR) → `main` (release PR) → automatic deploy.

## Deployment (Render)

The app runs on Render as a **Docker web service** with a **Render PostgreSQL** database, both in the Singapore region.
## Deployed URL - https://lifeledger-6koc.onrender.com/#/

| Environment variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` (no demo data; forwarded headers for Render's HTTPS proxy) |
| `DB_URL` | `jdbc:postgresql://<internal database hostname>:5432/lifeledger` |
| `DB_USERNAME`, `DB_PASSWORD` | from the Render database's Connections panel |
| `JWT_SECRET` | random, at least 32 characters (Render's **Generate** button) |
| `JWT_EXPIRATION` | `PT1H` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | the first ADMIN account, created at startup if missing |
| `PORT` | set by Render; the app listens on it |

Health check path: `/actuator/health`. Flyway creates the schema on the first start. The free plan sleeps after 15 minutes without traffic, so the first request after a pause takes 1-2 minutes.

**Render Blueprint (infrastructure as code).** [`render.yaml`](render.yaml) describes the same setup: the Docker web service and the PostgreSQL database, Singapore region, free plan, branch `main`, health check `/actuator/health`, and Render's auto-deploy off because CI deploys through the hook. To recreate the deployment, open the Render Dashboard, choose **New → Blueprint**, pick this repository, enter `ADMIN_EMAIL` and `ADMIN_PASSWORD` when asked, and apply. Then copy the new service's deploy hook into the GitHub secret `RENDER_DEPLOY_HOOK_URL`. In the Blueprint:

- `DATABASE_URL` comes from the database's connection string (`postgresql://user:password@host:5432/lifeledger`). At startup, `DatabaseUrlEnvironmentPostProcessor` turns it into the JDBC URL, user name and password. `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` still take priority when they are set, so the live service, which was set up by hand with the variables above, keeps working unchanged.
- `JWT_SECRET` is generated by Render (a random 256-bit value), and the admin login is typed into the Dashboard, so no secret is ever in the repository.

## Deployment on Railway (bonus)

The same image also runs on [Railway](https://railway.com) as a second platform: https://lifeledger-production.up.railway.app. The project has two services in the Southeast Asia region: a **PostgreSQL** database and the **LifeLedger** service, built from this repository's `Dockerfile`. No code changes were needed, because the app takes its port, database and secrets from environment variables.

| Environment variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `DB_URL` | `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}` (Railway reference variables, private network) |
| `DB_USERNAME`, `DB_PASSWORD` | `${{Postgres.PGUSER}}`, `${{Postgres.PGPASSWORD}}` |
| `JWT_SECRET` | random, at least 32 characters, different from Render's |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | the first ADMIN account, created at startup if missing |
| `PORT` | `8080`, the port of the generated public domain |

The service tracks branch `main` with **Wait for CI** on: Railway waits until the GitHub Actions run for the merged commit has passed before it builds and deploys. As on Render, only tested code from a release reaches production. Health check path: `/actuator/health`.

To recreate it: in a new Railway project, add PostgreSQL, then **GitHub Repo → shajid-60/LifeLedger** with the variables above. Then go to **Settings**: choose branch `main`, turn on **Wait for CI**, set the health check path, and use **Networking → Generate Domain** with port 8080.

## Monitoring (bonus)

```bash
docker compose --profile monitoring up --build
```

- **Actuator** exposes `/actuator/health`, `/actuator/info` and `/actuator/prometheus`. Every metric is tagged `application="lifeledger"`, and HTTP latency is recorded as a histogram for percentiles.
- **Prometheus** (http://localhost:9090) scrapes `/actuator/prometheus` every 15 seconds (`monitoring/prometheus.yml`). The endpoint needs no login.
- **Grafana** (http://localhost:3000, user `admin`, password `GRAFANA_ADMIN_PASSWORD` from `.env`) is provisioned from `monitoring/grafana/provisioning`: the Prometheus data source plus the **LifeLedger overview** dashboard. It shows status and uptime, requests per second by endpoint, responses by outcome, 5xx errors, p95 response time by endpoint, JVM heap, HikariCP database connections and CPU.

## Team workflow

`main` holds releases and `develop` is the integration branch. Each piece of work goes on a `feature/<mN>-<topic>` branch and reaches `develop` through a pull request with a green CI build and one approval: M1 reviews M2, M2 reviews M3, and M3 reviews M1. Commits follow Conventional Commits. Flyway migrations are never edited after they are merged; changes go in a new migration.
