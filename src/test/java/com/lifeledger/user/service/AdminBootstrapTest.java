package com.lifeledger.user.service;

import com.lifeledger.user.domain.Role;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.BeanUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminBootstrapTest {

    private final UserRepository users = mock(UserRepository.class);
    private final UserService userService = mock(UserService.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);

    @Test
    void createsAdmin_whenConfiguredAndMissing() {
        Role admin = BeanUtils.instantiateClass(Role.class);
        ReflectionTestUtils.setField(admin, "name", RoleName.ADMIN);
        when(userService.role(RoleName.ADMIN)).thenReturn(admin);

        bootstrap(" Admin@Example.com ", "Str0ngPass").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("admin@example.com");
        assertThat(saved.getValue().hasRole(RoleName.ADMIN)).isTrue();
        assertThat(encoder.matches("Str0ngPass", saved.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void doesNothing_whenNotConfigured_alreadyExists_orPasswordTooShort() {
        when(users.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);

        bootstrap("", "").run(null);
        bootstrap("taken@example.com", "Str0ngPass").run(null);
        bootstrap("new@example.com", "short").run(null);

        verify(users, never()).save(any());
    }

    private AdminBootstrap bootstrap(String email, String password) {
        return new AdminBootstrap(users, userService, encoder, email, password);
    }
}
