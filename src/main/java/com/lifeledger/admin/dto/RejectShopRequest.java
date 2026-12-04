package com.lifeledger.admin.dto;

import jakarta.validation.constraints.Size;

/** Optional body of {@code POST /admin/repair-shops/{id}/reject}. */
public record RejectShopRequest(@Size(max = 500) String reason) {
}
