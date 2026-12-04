# LifeLedger — Architecture

LifeLedger is a **layered monolith, packaged by feature**. One Spring Boot container serves the REST API (`/api/v1`) and Swagger UI, backed by PostgreSQL. Spring Security guards every request, the service layer enforces ownership and business rules, and repositories are the only code that touches the database.

## Deployment view

```mermaid
flowchart TB
    browser["Clients: Swagger UI, Postman, any HTTP client<br/>(phone camera opens the public passport via QR)"]

    subgraph container["Spring Boot container (Docker) — /api/v1 + Swagger UI"]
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

## Layers inside each feature package

```mermaid
flowchart LR
    c["controller<br/>REST, validation, DTOs in/out"] --> s["service<br/>business rules, @Transactional,<br/>ownership checks, publishes events"]
    s --> r["repository<br/>Spring Data JPA"]
    r --> d[("PostgreSQL")]
    s -. "maps with" .-> m["mapper<br/>MapStruct or of(...)"]
    m -.-> dto["dto"]
    s -.-> dom["domain<br/>JPA entities"]
```

Entities never leave the service layer; controllers only see DTOs.

## Package structure

```
com.lifeledger
├── common         exception handler, ProblemDetail, BaseEntity, config    (M1)
├── auth           JWT, filters, login/logout                              (M1)
├── user           users, roles                                            (M1)
├── repairshop     applications, approval                                  (M1)
├── admin          admin endpoints                                         (M1)
├── audit          domain events, listener, audit log                      (M1)
├── product        products, categories, validation strategies             (M2)
├── warranty       warranties                                              (M2)
├── passport       QR, public and shared views, access grants              (M2)
├── servicerecord  service records, parts                                  (M3)
├── ownership      transfers (State pattern), ownership history, timeline  (M3)
└── lookup         adapters: M3's view of M1/M2 services                 (M3)
```

M3 depends only on the small interfaces in `lookup` (`ProductDirectory`, `UserDirectory`, `RepairShopDirectory`, `WarrantyDirectory`). Each is implemented by an adapter that calls the owning module's service (`ProductService`, `AccessGrantService`, `WarrantyService`, `UserService`, `RepairShopService`). This let M3 be built and tested before M1 and M2 existed; when they were merged, only the adapters changed and M3's services stayed the same (Adapter pattern).

## Cross-module contracts

| From → To | Contract | Implemented by |
|---|---|---|
| M1 → M3 | `RepairShopQueryService.isApproved(shopId)`, `findApprovedShopIdByManager(userId)` | `RepairShopService` |
| M1 → M2, M3 | `CurrentUserProvider`, `AuditableEvent` (M2/M3 publish, M1 stores) | `SecurityContextCurrentUserProvider`, `AuditEventListener` |
| M2 → M3 | `ProductAccessService.canViewHistory(productId, userId)` | `AccessGrantService` |
| M2 → M3 | `ProductRegisteredEvent` opens the first ownership-history row | `InitialOwnerListener` |
| M3 → M2 | Completing a transfer calls `ProductService.changeOwner(...)` and `AccessGrantService.revokeAll(productId)` in one transaction | `OwnershipTransferService` via `ProductDirectoryAdapter` |

## Design patterns

| Pattern | Where | Owner |
|---|---|---|
| Strategy | `ProductValidationStrategy` → `LaptopValidationStrategy`, `DesktopValidationStrategy`; `ProductValidator` picks the bean named by the category | M2 |
| State | `TransferState` → `PendingState`, `AcceptedState`, `CompletedState`, `RejectedState`, `CancelledState` | M3 |
| Singleton | Each `TransferState` class has one shared `INSTANCE` (private constructor); Spring beans are singletons | M3, all |
| Factory | `TimelineEventFactory` creates each kind of timeline event | M3 |
| Proxy | `CachingQrCodeGenerator` caches QR images in front of `ZxingQrCodeGenerator` | M2 |
| Observer | `ApplicationEventPublisher` + `AuditEventListener`; `ProductRegisteredEvent` + `InitialOwnerListener` | M1 (listener), M2 + M3 (publishers) |
| Chain of Responsibility | `JwtAuthenticationFilter` in the Spring Security filter chain | M1 |
| Adapter | `lookup.*Adapter` classes translate M3's interfaces to M1/M2 services | M3 |
| Repository | Spring Data JPA repositories per aggregate | All |
| DTO + Mapper | Request/response records; `ServiceRecordMapper` (MapStruct) and static `of(...)` factories; entities never leave the service layer | All |
| Builder | `Jwts.builder()`, `UriComponentsBuilder` | M1, M2 |

## Ownership transfer state machine (M3)

```mermaid
stateDiagram-v2
    [*] --> PENDING : initiate (current owner)
    PENDING --> ACCEPTED : accept (recipient)
    PENDING --> REJECTED : reject (recipient)
    PENDING --> CANCELLED : cancel (current owner)
    ACCEPTED --> CANCELLED : cancel (current owner)
    ACCEPTED --> COMPLETED : complete (current owner)
    COMPLETED --> [*]
    REJECTED --> [*]
    CANCELLED --> [*]
```

Any other transition throws `InvalidStateTransitionException` → **409 Conflict**. Completing a transfer changes the owner, closes the old `ownership_history` row and opens a new one, revokes all access grants, and gives the recipient the SELLER role, all in one transaction.
