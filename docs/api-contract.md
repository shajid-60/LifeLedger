# LifeLedger — API Contract

Status: **final, implemented in v1.0.0;** v1.0.3 added `GET /service-records` and `productId` on the public passport for the website. All 51 endpoints below exist in the code (checked against the controllers). A change needs a reviewed PR that updates this file.

10 controllers. Full CRUD on 4 entities: Product, Warranty, ServiceRecord, RepairShop. All paths start with `/api/v1`.

## Conventions

| Case | Response |
|---|---|
| Create | `201 Created` + `Location` header |
| Delete | `204 No Content` |
| Validation error | `400 Bad Request` |
| No or invalid token | `401 Unauthorized` |
| Wrong role or not the owner | `403 Forbidden` |
| Not found | `404 Not Found` |
| Duplicate or invalid state transition | `409 Conflict` |

- Errors are `ProblemDetail` (RFC 7807) from one `GlobalExceptionHandler`; no stack traces in responses.
- Lists are paged: `?page=0&size=20&sort=createdAt,desc`, returning Spring's `Page` JSON.
- Auth: `Authorization: Bearer <JWT>`, token valid 1 h.
- Dates are ISO-8601 (`2026-11-19`, `2026-11-19T10:15:30Z`).

Example error:

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "Cannot complete a transfer in state PENDING",
  "instance": "/api/v1/ownership-transfers/42/complete"
}
```

---

## Member 1 — Identity, Access & Administration

| Controller | Method and path | Access | Notes |
|---|---|---|---|
| AuthController | `POST /auth/register` | Public | Chooses SELLER or BUYER; ADMIN is seeded, REPAIR_SHOP is granted on approval |
| AuthController | `POST /auth/login` | Public | Returns JWT (1 h) |
| AuthController | `POST /auth/logout` | Authenticated | Adds token `jti` to `revoked_tokens` |
| AuthController | `GET /auth/me`, `PUT /auth/me` | Authenticated | View or update own profile |
| RepairShopController | `POST /repair-shops` | SELLER, BUYER | Apply; status PENDING |
| RepairShopController | `GET /repair-shops`, `GET /repair-shops/{id}` | Public | Approved shops only |
| RepairShopController | `GET /repair-shops/me` | Authenticated | Your own shop, any status |
| RepairShopController | `PUT /repair-shops/{id}` | REPAIR_SHOP (own) | Edit profile |
| RepairShopController | `DELETE /repair-shops/{id}` | ADMIN | Sets SUSPENDED, removes REPAIR_SHOP role |
| AdminController | `GET /admin/users`, `PATCH /admin/users/{id}/status`, `PUT /admin/users/{id}/roles` | ADMIN | Manage accounts |
| AdminController | `GET /admin/repair-shops?status=PENDING` | ADMIN | Review queue |
| AdminController | `POST /admin/repair-shops/{id}/approve`, `POST /admin/repair-shops/{id}/reject` | ADMIN | Approve grants REPAIR_SHOP |
| AdminController | `GET /admin/audit-events` | ADMIN | Filter by actor, entity, date |

### M1 request and response shapes

`POST /auth/register`: `{ "name": "Seller One", "email": "seller@example.com", "password": "Secret123", "role": "SELLER" }` → `201`, `Location: /api/v1/auth/me`, body `{ "id", "name", "email", "roles": ["SELLER"], "enabled": true, "createdAt" }`. Duplicate email → `409`; role other than SELLER/BUYER, or a password without a letter and a digit or shorter than 8 → `400`.

`POST /auth/login`: `{ "email": "seller@example.com", "password": "Secret123" }` → `200`:

```json
{ "accessToken": "eyJhbGciOiJIUzI1NiJ9...", "tokenType": "Bearer", "expiresIn": 3600,
  "expiresAt": "2026-11-28T11:15:30Z", "user": { "id": 3, "name": "Seller One", "email": "seller@example.com", "roles": ["SELLER"], "enabled": true, "createdAt": "..." } }
```

Wrong email or password → `401` ("Invalid email or password"); correct password on a disabled account → `403`.

`POST /auth/logout` (with the token) → `204`; the token is rejected afterwards. `PUT /auth/me`: `{ "name": "New Name", "currentPassword": "Secret123", "newPassword": "Another456" }` (the password fields are optional, but `newPassword` needs `currentPassword`; a wrong current password → `400`).

`POST /repair-shops`: `{ "name": "FixIt Khulna", "address": "12 KDA Avenue, Khulna", "licenceNo": "LIC-KHL-0001" }` → `201`, `Location: /api/v1/repair-shops/me`, body `{ "id", "managerId", "name", "address", "licenceNo", "status": "PENDING", "approvedBy": null, "approvedAt": null, "createdAt" }`. Already has a shop (not REJECTED) or licence taken → `409`; not a SELLER or BUYER → `403`. A REJECTED applicant's next `POST` re-uses the same shop and returns it to PENDING.

`GET /repair-shops` (public) items: `{ "id", "name", "address", "licenceNo", "approvedAt" }` (no manager id).

`POST /admin/repair-shops/{id}/approve` → `200` with the shop (`APPROVED`); from REJECTED or APPROVED → `409`. `.../reject` takes an optional `{ "reason": "..." }`; only from PENDING. `DELETE /repair-shops/{id}` → `204`; only from APPROVED.

`PATCH /admin/users/{id}/status`: `{ "enabled": false }` → `200` with the profile; disabling yourself → `400`. `PUT /admin/users/{id}/roles`: `{ "roles": ["SELLER", "BUYER"] }` → `200`; REPAIR_SHOP is kept as it is (asking to add it → `400`); removing your own ADMIN → `400`.

`GET /admin/audit-events` items: `{ "id", "actorId", "actorEmail", "action": "PRODUCT_REGISTERED", "entityType": "Product", "entityId": 5, "details": { ... }, "occurredAt" }`, newest first. Filters are optional; `from` is inclusive and `to` exclusive (ISO-8601 instants).

## Member 2 — Product & Passport

| Controller | Method and path | Access | Notes |
|---|---|---|---|
| CategoryController | `GET /categories` | Public | LAPTOP, DESKTOP |
| ProductController | `POST /products` | SELLER | Strategy validates by category; generates `public_code` |
| ProductController | `GET /products?search=&category=&status=` | Authenticated | Own products, paged |
| ProductController | `GET /products/{id}`, `PUT /products/{id}` | Owner, ADMIN | |
| ProductController | `DELETE /products/{id}` | Owner | Deletes if no history, otherwise archives |
| ProductController | `GET /products/{id}/qr` | Owner | `image/png` QR pointing to the public passport URL |
| WarrantyController | `POST /products/{id}/warranties`, `GET /products/{id}/warranties` | Owner (GET also share holders) | |
| WarrantyController | `PUT /products/{id}/warranties/{wid}`, `DELETE /products/{id}/warranties/{wid}` | Owner | |
| PassportController | `POST /products/{id}/access-grants`, `GET /products/{id}/access-grants`, `DELETE /products/{id}/access-grants/{grantId}` | Owner | Share full history with a BUYER by email |
| PassportController | `GET /passport/{publicCode}` | Public | Limited view: model, category, record count and dates, verification labels; no serial, no owner |
| PassportController | `GET /passport/{publicCode}/full` | BUYER with active grant, owner, ADMIN | Full history |

### M2 request and response shapes

`POST /products`

```json
{ "categoryCode": "LAPTOP", "serialNumber": "CN-0XPS13-2024-7781", "brand": "Dell", "model": "XPS 13 9340", "purchaseDate": "2024-03-10" }
```

Response `201`, `Location: /api/v1/products/5`:

```json
{
  "id": 5,
  "publicCode": "LL7K2M9QXH4R",
  "category": { "id": 1, "code": "LAPTOP", "name": "Laptop" },
  "serialNumber": "CN-0XPS13-2024-7781",
  "brand": "Dell",
  "model": "XPS 13 9340",
  "purchaseDate": "2024-03-10",
  "status": "ACTIVE",
  "ownerId": 3,
  "createdAt": "2026-11-28T10:15:30Z",
  "updatedAt": "2026-11-28T10:15:30Z"
}
```

Errors: not a SELLER → `403`; a category rule broken (serial format, purchase date too early) or unknown category → `400` listing every problem in `detail`; the same brand and serial already registered → `409`. `PUT /products/{id}` takes the same body without `categoryCode`; an archived product → `409`. `DELETE` → `204`, whether the product was deleted or archived.

`POST /products/{id}/warranties`: `{ "provider": "Dell Premium Care", "startDate": "2024-03-10", "endDate": "2027-03-10", "terms": "Parts and labour" }` → `201` with `id`, `productId`, the fields above, `active` (today is inside the period) and `createdAt`. `endDate` not after `startDate` → `400` (`errors.endAfterStart`).

`POST /products/{id}/access-grants`: `{ "granteeEmail": "buyer@example.com", "expiresAt": "2026-12-28T00:00:00Z" }`. `expiresAt` is optional: 30 days by default, at most 365.

```json
{ "id": 4, "productId": 5, "grantee": { "id": 7, "name": "Buyer One", "email": "buyer@example.com" },
  "expiresAt": "2026-12-28T00:00:00Z", "revokedAt": null, "status": "ACTIVE", "createdAt": "2026-11-28T10:15:30Z" }
```

Errors: unknown email → `404`; not a BUYER, or yourself → `400`; already holds an active grant → `409`. `status` is `ACTIVE`, `EXPIRED` or `REVOKED`. A second revoke → `409`.

`GET /passport/{publicCode}` (the code is case-insensitive):

```json
{
  "productId": 5,
  "publicCode": "LL7K2M9QXH4R",
  "brand": "Dell",
  "model": "XPS 13 9340",
  "category": { "id": 1, "code": "LAPTOP", "name": "Laptop" },
  "status": "ACTIVE",
  "registeredAt": "2026-11-28T10:15:30Z",
  "verifiedServiceCount": 2,
  "serviceDates": ["2026-06-15", "2026-03-01"],
  "lastServiceDate": "2026-06-15",
  "underWarranty": true,
  "labels": ["VERIFIED_SERVICE_HISTORY", "HAS_VOIDED_RECORDS", "UNDER_WARRANTY"]
}
```

`GET /passport/{publicCode}/full` → `{ "product": {...}, "owner": { "id", "name" }, "labels": [...], "warranties": [...], "serviceRecords": [...], "ownershipHistory": [...], "timeline": [...] }`, using the same item shapes as the endpoints above and M3's below. No active grant → `403`.

`productId` lets an approved repair shop that scanned the QR code add a service record; every product endpoint still checks ownership or a grant.

`GET /products/{id}/qr?size=300` → `image/png` (size clamped to 128-1024) encoding `<host>/passport/{publicCode}`, the website's passport page (`lifeledger.passport.base-url` overrides the host).

## Member 3 — Service History & Ownership

| Controller | Method and path | Access | Notes |
|---|---|---|---|
| ServiceRecordController | `POST /products/{productId}/service-records` | REPAIR_SHOP (APPROVED) | With parts list; 403 if shop not approved |
| ServiceRecordController | `GET /products/{productId}/service-records` | Owner, share holder, ADMIN | Voided records shown with a label |
| ServiceRecordController | `GET /service-records` | REPAIR_SHOP (APPROVED) | Your own shop's records, paged, voided included |
| ServiceRecordController | `GET /service-records/{id}`, `PUT /service-records/{id}` | Creating shop | PUT only within 24 h; audited |
| ServiceRecordController | `DELETE /service-records/{id}` | Creating shop, ADMIN | Voids with reason; never hard-deletes |
| PartController | `GET /parts` | Authenticated | Part catalogue |
| PartController | `POST /parts` | REPAIR_SHOP, ADMIN | Add a part |
| OwnershipController | `POST /ownership-transfers` | SELLER (current owner) | `productId`, `recipientEmail` → PENDING |
| OwnershipController | `GET /ownership-transfers?direction=incoming\|outgoing` | Authenticated | Own transfers only; both directions when omitted |
| OwnershipController | `GET /ownership-transfers/{id}` | Sender, recipient, ADMIN | One transfer |
| OwnershipController | `POST /ownership-transfers/{id}/accept`, `POST /ownership-transfers/{id}/reject` | Recipient | |
| OwnershipController | `POST /ownership-transfers/{id}/cancel`, `POST /ownership-transfers/{id}/complete` | Sender | Complete runs in one transaction |
| OwnershipController | `GET /products/{id}/ownership-history` | Owner, share holder, ADMIN | |
| OwnershipController | `GET /products/{id}/timeline` | Owner, share holder, ADMIN | Service, ownership and warranty events merged by date |

### M3 request and response shapes

`POST /products/{productId}/service-records`

```json
{
  "serviceDate": "2026-11-19",
  "serviceType": "REPAIR",
  "description": "Replaced battery and cleaned fan",
  "cost": 4500.00,
  "evidenceUrl": "https://example.com/invoice-123.pdf",
  "parts": [
    { "partId": 3, "quantity": 1, "genuine": true }
  ]
}
```

Response `201`, `Location: /api/v1/service-records/17`:

```json
{
  "id": 17,
  "productId": 5,
  "repairShop": { "id": 2, "name": "FixIt Khulna" },
  "serviceDate": "2026-11-19",
  "serviceType": "REPAIR",
  "description": "Replaced battery and cleaned fan",
  "cost": 4500.00,
  "evidenceUrl": "https://example.com/invoice-123.pdf",
  "parts": [
    { "partId": 3, "name": "Battery 56Wh", "partNumber": "BAT-56", "quantity": 1, "genuine": true }
  ],
  "voided": false,
  "voidReason": null,
  "editableUntil": "2026-11-20T10:15:30Z",
  "createdAt": "2026-11-19T10:15:30Z"
}
```

`DELETE /service-records/{id}` body: `{ "reason": "Entered on the wrong product" }` → `204`. A missing reason → `400`.

`POST /parts`: `{ "name": "Battery 56Wh", "partNumber": "BAT-56", "kind": "BATTERY" }` → `201`; a duplicate `partNumber` → `409`.

`POST /ownership-transfers`

```json
{ "productId": 5, "recipientEmail": "buyer@example.com" }
```

Response `201`:

```json
{
  "id": 42,
  "productId": 5,
  "fromUser": { "id": 3, "name": "Seller One" },
  "toUser": { "id": 7, "name": "Buyer One" },
  "status": "PENDING",
  "createdAt": "2026-11-19T10:15:30Z",
  "acceptedAt": null,
  "completedAt": null
}
```

Errors: not the current owner → `403`; transfer to self → `400`; the product already has an open transfer → `409`; unknown recipient email → `404`.

`POST /ownership-transfers/{id}/accept|reject|cancel|complete` → `200` with the updated transfer; an invalid transition → `409`.

`GET /products/{id}/ownership-history` → `[{ "owner": { "id": 3, "name": "Seller One" }, "ownedFrom": "...", "ownedTo": null }]`

`GET /products/{id}/timeline` → events sorted by date, newest first. SERVICE and WARRANTY events are dated at the start of the service or warranty-start day (UTC). The list also includes an OWNERSHIP "Product registered" event at the product's creation time:

```json
[
  { "date": "2026-11-19T10:15:30Z", "type": "SERVICE", "title": "REPAIR by FixIt Khulna", "refId": 17, "voided": false },
  { "date": "2026-10-01T00:00:00Z", "type": "OWNERSHIP", "title": "Ownership transferred", "refId": 42 },
  { "date": "2026-06-01T00:00:00Z", "type": "WARRANTY", "title": "Warranty started: Dell Care", "refId": 9 }
]
```

---

## Cross-module service interfaces

These are Java contracts, not HTTP endpoints. Each owner publishes the interface first; the others code against it.

```java
// M1 -> M3  (package com.lifeledger.repairshop)
public interface RepairShopQueryService {
    boolean isApproved(Long shopId);
    Optional<Long> findApprovedShopIdByManager(Long userId);
}

// M1 -> M2, M3  (package com.lifeledger.common.security)
public interface CurrentUserProvider {
    Long currentUserId();              // 401 if nobody is logged in
    AuthenticatedUser currentUser();   // id, email, roles
    boolean hasRole(String role);      // e.g. hasRole("ADMIN")
}
public record AuthenticatedUser(Long id, String email, Set<String> roles) {}

// M1 <- M2, M3  (package com.lifeledger.audit) — publish with ApplicationEventPublisher
public record AuditableEvent(Long actorId, String action, String entityType, Long entityId,
                             Map<String, Object> details, Instant occurredAt) {
    static AuditableEvent of(Long actorId, String action, String entityType, Long entityId,
                             Map<String, Object> details);   // sets occurredAt = now
}

// M2 -> M3  (package com.lifeledger.passport)
public interface ProductAccessService {
    boolean canViewHistory(Long productId, Long userId);
}

// M2, called by M3 when a transfer completes (same transaction)
ProductService.changeOwner(Long productId, Long newOwnerId);
AccessGrantService.revokeAll(Long productId);
```

## Sign-off

- [x] Shahriar (M1)
- [x] Ariful (M2)
- [x] Majharul (M3)
