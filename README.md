# LifeLedger

A digital product passport for laptops and desktops. Every device gets a public passport (reachable by QR code) that records its verified service history, warranties and owners. Buyers of second-hand devices can see what really happened to the machine before they pay.

- **Sellers** register products, share full history with a prospective buyer, and transfer ownership.
- **Approved repair shops** add service records (repairs, maintenance, inspections) with the parts used.
- **Buyers** view the full history of a device shared with them and accept transfers.
- **Admins** approve repair shops, manage users and read the audit log.
- **Anyone** can scan a device's QR code and see its public passport without an account.

## Tech stack

| Area | Choice |
|---|---|
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Security, Validation, Actuator) |
| Database | PostgreSQL 16, schema managed by Flyway |
| API docs | springdoc-openapi (Swagger UI) |
| Mapping | MapStruct, Lombok |
| Tests | JUnit 5, Mockito, Spring MockMvc, Testcontainers (real PostgreSQL), JaCoCo coverage |
| Delivery | Docker, docker compose, GitHub Actions CI, Render |
| Monitoring (bonus) | Micrometer, Prometheus, Grafana |

## Quick start

You need Docker Desktop. Java is only needed to run tests or the app outside Docker.

```bash
cp .env.example .env          # Windows: copy .env.example .env, then edit the values
docker compose up --build
```

- App: http://localhost:8080 (or the `APP_PORT` you set in `.env`)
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

This runs the unit tests and the integration tests. The integration tests start a throwaway PostgreSQL 16 container, so Docker must be running. The coverage report is written to `target/site/jacoco/index.html`. CI runs the same command on every pull request.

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

## Architecture

A layered monolith, packaged by feature: controller → service → repository, DTOs at the edge, and entities never leave the service layer. Details and diagrams are in [docs/architecture.md](docs/architecture.md), [docs/erd.md](docs/erd.md) (15 tables) and [docs/use-case.md](docs/use-case.md). The full REST API is in [docs/api-contract.md](docs/api-contract.md).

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

- **Stateless JWT (HS256):** the token carries the user id, email, roles and a random `jti`. `JwtAuthenticationFilter`, one link in the security filter chain, checks the signature, expiry and the `revoked_tokens` list. It then re-reads the user, so a disabled account is locked out immediately and new roles (such as REPAIR_SHOP after approval) apply without logging in again.
- **Public:** register, login, `GET /categories`, `GET /passport/{code}` (not `/full`), `GET /repair-shops`, Swagger UI, `/actuator/health`, `/info` and `/prometheus`. `/api/v1/admin/**` is ADMIN only. Everything else needs a token. Per-action rules (owner, approved shop) live in the services.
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

## Monitoring (bonus)

```bash
docker compose --profile monitoring up --build
```

Prometheus (http://localhost:9090) scrapes `/actuator/prometheus`, and Grafana (http://localhost:3000, `admin` / `admin`) has Prometheus pre-configured as its data source. `/actuator/prometheus` needs no login, so Prometheus can scrape it.

## Team workflow

`main` holds releases and `develop` is the integration branch. Each piece of work goes on a `feature/<mN>-<topic>` branch and reaches `develop` through a pull request with a green CI build and one approval: M1 reviews M2, M2 reviews M3, and M3 reviews M1. Commits follow Conventional Commits. Flyway migrations are never edited after they are merged; changes go in a new migration.
