package com.lifeledger.admin.dto;

import com.lifeledger.user.domain.RoleName;
import jakarta.validation.constraints.NotEmpty;

import java.util.Set;

/**
 * Body of {@code PUT /admin/users/{id}/roles}: the user's complete new set of roles.
 * REPAIR_SHOP is not set here; it follows shop approval and suspension and is kept as it is.
 */
public record UserRolesRequest(@NotEmpty Set<RoleName> roles) {
}
