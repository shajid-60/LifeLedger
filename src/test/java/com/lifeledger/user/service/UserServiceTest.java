package com.lifeledger.user.service;

import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.repository.RoleRepository;
import com.lifeledger.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.lifeledger.user.UserFixtures.role;
import static com.lifeledger.user.UserFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The user lookups and role changes other modules rely on: email matching, role checks, granting and
 * revoking roles (used when a repair shop is approved or suspended).
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository users;
    @Mock private RoleRepository roles;
    @InjectMocks private UserService service;

    @Test
    void findByEmail_trimsAndLowerCasesTheEmail() {
        service.findByEmail("  Bina.Buyer@Example.COM ");

        verify(users).findByEmailIgnoreCase("bina.buyer@example.com");
    }

    @Test
    void findAllById_isPassedThroughToTheRepository() {
        User seller = user(3L, "seller@example.com", "hash", RoleName.SELLER);
        when(users.findAllById(Set.of(3L))).thenReturn(List.of(seller));

        assertThat(service.findAllById(Set.of(3L))).containsExactly(seller);
    }

    @Test
    void hasRole_trueOnlyForARoleTheUserHas_falseForUnknownUser() {
        when(users.findById(3L)).thenReturn(Optional.of(user(3L, "seller@example.com", "hash", RoleName.SELLER)));
        when(users.findById(99L)).thenReturn(Optional.empty());

        assertThat(service.hasRole(3L, RoleName.SELLER)).isTrue();
        assertThat(service.hasRole(3L, RoleName.ADMIN)).isFalse();
        assertThat(service.hasRole(99L, RoleName.SELLER)).isFalse();
    }

    @Test
    void grantRole_addsTheRoleFromTheDatabase() {
        User seller = user(3L, "seller@example.com", "hash", RoleName.SELLER);
        when(users.findById(3L)).thenReturn(Optional.of(seller));
        when(roles.findByName(RoleName.REPAIR_SHOP)).thenReturn(Optional.of(role(RoleName.REPAIR_SHOP)));

        service.grantRole(3L, RoleName.REPAIR_SHOP);

        assertThat(seller.roleNames()).containsExactlyInAnyOrder("SELLER", "REPAIR_SHOP");
    }

    @Test
    void grantRole_twice_keepsOneCopy() {
        User shop = user(4L, "shop@example.com", "hash", RoleName.SELLER, RoleName.REPAIR_SHOP);
        when(users.findById(4L)).thenReturn(Optional.of(shop));
        when(roles.findByName(RoleName.REPAIR_SHOP)).thenReturn(Optional.of(role(RoleName.REPAIR_SHOP)));

        service.grantRole(4L, RoleName.REPAIR_SHOP);

        assertThat(shop.getRoles()).hasSize(2);
    }

    @Test
    void revokeRole_removesOnlyThatRole() {
        User shop = user(4L, "shop@example.com", "hash", RoleName.SELLER, RoleName.REPAIR_SHOP);
        when(users.findById(4L)).thenReturn(Optional.of(shop));

        service.revokeRole(4L, RoleName.REPAIR_SHOP);

        assertThat(shop.roleNames()).containsExactly("SELLER");
    }

    @Test
    void grantRole_unknownUser_isNotFound() {
        when(users.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.grantRole(99L, RoleName.BUYER)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void role_missingFromTheDatabase_failsLoudly() {
        when(roles.findByName(RoleName.BUYER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.role(RoleName.BUYER))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("BUYER");
    }
}
