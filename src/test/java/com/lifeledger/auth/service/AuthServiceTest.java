package com.lifeledger.auth.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.auth.domain.RevokedToken;
import com.lifeledger.auth.dto.LoginRequest;
import com.lifeledger.auth.dto.ProfileResponse;
import com.lifeledger.auth.dto.RegisterRequest;
import com.lifeledger.auth.dto.RegisterRequest.AccountType;
import com.lifeledger.auth.dto.TokenResponse;
import com.lifeledger.auth.dto.UpdateProfileRequest;
import com.lifeledger.auth.repository.RevokedTokenRepository;
import com.lifeledger.auth.security.JwtProperties;
import com.lifeledger.auth.security.JwtService;
import com.lifeledger.auth.security.JwtService.TokenClaims;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.repository.RoleRepository;
import com.lifeledger.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import static com.lifeledger.user.UserFixtures.role;
import static com.lifeledger.user.UserFixtures.user;
import static com.lifeledger.user.UserFixtures.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AuthService}: repositories and the current user are mocked; password
 * hashing (BCrypt, low cost for speed) and JWT issuing are real so the rules are tested for real.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final String PASSWORD = "Secret123";

    @Mock private UserRepository users;
    @Mock private RoleRepository roles;
    @Mock private RevokedTokenRepository revokedTokens;
    @Mock private CurrentUserProvider currentUser;
    @Mock private ApplicationEventPublisher events;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private JwtService jwt;
    private AuthService service;

    @BeforeEach
    void setUp() {
        jwt = new JwtService(new JwtProperties("unit-test-secret-0123456789-abcdefghijklmnop", Duration.ofHours(1)),
                clock);
        service = new AuthService(users, roles, revokedTokens, passwordEncoder, jwt, currentUser, events, clock);
    }

    // ---- register ---------------------------------------------------------------------------

    @Test
    void register_newSeller_savesLowerCaseEmailAndBcryptHash_andPublishesEvent() {
        when(users.existsByEmailIgnoreCase("seller@example.com")).thenReturn(false);
        when(roles.findByName(RoleName.SELLER)).thenReturn(Optional.of(role(RoleName.SELLER)));
        when(users.saveAndFlush(any(User.class))).thenAnswer(inv -> withId(inv.getArgument(0), 7L));

        ProfileResponse profile = service.register(
                new RegisterRequest("  Seller One ", " Seller@Example.COM ", PASSWORD, AccountType.SELLER));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("seller@example.com");
        assertThat(saved.getValue().getName()).isEqualTo("Seller One");
        assertThat(saved.getValue().getPasswordHash()).startsWith("$2").isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, saved.getValue().getPasswordHash())).isTrue();
        assertThat(profile.id()).isEqualTo(7L);
        assertThat(profile.roles()).containsExactly("SELLER");
        assertThat(publishedEvent().action()).isEqualTo("USER_REGISTERED");
    }

    @Test
    void register_duplicateEmail_throwsConflict_andSavesNothing() {
        when(users.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(
                new RegisterRequest("X", "Taken@example.com", PASSWORD, AccountType.BUYER)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("taken@example.com");
        verify(users, never()).saveAndFlush(any());
        verify(events, never()).publishEvent(any());
    }

    // ---- login ------------------------------------------------------------------------------

    @Test
    void login_correctPassword_returnsBearerTokenForOneHour() {
        User seller = user(7L, "seller@example.com", passwordEncoder.encode(PASSWORD), RoleName.SELLER);
        when(users.findByEmailIgnoreCase("seller@example.com")).thenReturn(Optional.of(seller));

        TokenResponse token = service.login(new LoginRequest(" SELLER@example.com ", PASSWORD));

        assertThat(token.tokenType()).isEqualTo("Bearer");
        assertThat(token.expiresIn()).isEqualTo(3600);
        assertThat(token.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(1)));
        assertThat(jwt.parse(token.accessToken())).hasValueSatisfying(claims -> {
            assertThat(claims.userId()).isEqualTo(7L);
            assertThat(claims.roles()).containsExactly("SELLER");
        });
        assertThat(publishedEvent().action()).isEqualTo("USER_LOGGED_IN");
    }

    @Test
    void login_wrongPassword_andUnknownEmail_failTheSameWay() {
        User seller = user(7L, "seller@example.com", passwordEncoder.encode(PASSWORD), RoleName.SELLER);
        when(users.findByEmailIgnoreCase("seller@example.com")).thenReturn(Optional.of(seller));
        when(users.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("seller@example.com", "Wrong1234")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");
        assertThatThrownBy(() -> service.login(new LoginRequest("nobody@example.com", PASSWORD)))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");
        verify(events, never()).publishEvent(any());
    }

    @Test
    void login_disabledAccount_rejectedOnlyAfterPasswordCheck() {
        User disabled = user(7L, "seller@example.com", passwordEncoder.encode(PASSWORD), RoleName.SELLER);
        disabled.setEnabled(false);
        when(users.findByEmailIgnoreCase("seller@example.com")).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> service.login(new LoginRequest("seller@example.com", PASSWORD)))
                .isInstanceOf(DisabledException.class);
        // A wrong password on a disabled account does not reveal that the account exists
        assertThatThrownBy(() -> service.login(new LoginRequest("seller@example.com", "Wrong1234")))
                .isInstanceOf(BadCredentialsException.class);
    }

    // ---- logout -----------------------------------------------------------------------------

    @Test
    void logout_storesTheTokenIdUntilItWouldHaveExpired() {
        TokenClaims claims = new TokenClaims("jti-1", 7L, "seller@example.com", Set.of("SELLER"),
                NOW.plus(Duration.ofMinutes(40)));
        when(revokedTokens.existsByJti("jti-1")).thenReturn(false);

        service.logout(claims);

        ArgumentCaptor<RevokedToken> saved = ArgumentCaptor.forClass(RevokedToken.class);
        verify(revokedTokens).save(saved.capture());
        assertThat(saved.getValue().getJti()).isEqualTo("jti-1");
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(40)));
        assertThat(saved.getValue().getRevokedAt()).isEqualTo(NOW);
        assertThat(publishedEvent().action()).isEqualTo("USER_LOGGED_OUT");
    }

    @Test
    void logout_twice_doesNotStoreTwice_andWithoutTokenIs401() {
        TokenClaims claims = new TokenClaims("jti-1", 7L, "a@example.com", Set.of(), NOW.plusSeconds(60));
        when(revokedTokens.existsByJti("jti-1")).thenReturn(true);

        service.logout(claims);

        verify(revokedTokens, never()).save(any());
        assertThatThrownBy(() -> service.logout(null)).isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }

    // ---- profile ----------------------------------------------------------------------------

    @Test
    void updateMe_withCorrectCurrentPassword_renamesAndRehashes() {
        User me = user(7L, "seller@example.com", passwordEncoder.encode(PASSWORD), RoleName.SELLER);
        when(currentUser.currentUserId()).thenReturn(7L);
        when(users.findById(7L)).thenReturn(Optional.of(me));

        ProfileResponse profile = service.updateMe(new UpdateProfileRequest(" New Name ", PASSWORD, "Another456"));

        assertThat(profile.name()).isEqualTo("New Name");
        assertThat(passwordEncoder.matches("Another456", me.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches(PASSWORD, me.getPasswordHash())).isFalse();
        assertThat(publishedEvent().details()).containsEntry("passwordChanged", true);
    }

    @Test
    void updateMe_wrongCurrentPassword_keepsOldPassword() {
        String oldHash = passwordEncoder.encode(PASSWORD);
        User me = user(7L, "seller@example.com", oldHash, RoleName.SELLER);
        when(currentUser.currentUserId()).thenReturn(7L);
        when(users.findById(7L)).thenReturn(Optional.of(me));

        assertThatThrownBy(() -> service.updateMe(new UpdateProfileRequest("Name", "Wrong1234", "Another456")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Current password");
        assertThat(me.getPasswordHash()).isEqualTo(oldHash);
    }

    @Test
    void updateMe_nameOnly_doesNotTouchPassword() {
        String oldHash = passwordEncoder.encode(PASSWORD);
        User me = user(7L, "seller@example.com", oldHash, RoleName.SELLER);
        when(currentUser.currentUserId()).thenReturn(7L);
        when(users.findById(7L)).thenReturn(Optional.of(me));

        service.updateMe(new UpdateProfileRequest("Only Name", null, null));

        assertThat(me.getName()).isEqualTo("Only Name");
        assertThat(me.getPasswordHash()).isEqualTo(oldHash);
    }

    @Test
    void purgeExpiredRevocations_deletesRowsExpiredBeforeNow() {
        when(revokedTokens.deleteExpired(NOW)).thenReturn(3);

        assertThat(service.purgeExpiredRevocations()).isEqualTo(3);
    }

    private AuditableEvent publishedEvent() {
        ArgumentCaptor<AuditableEvent> event = ArgumentCaptor.forClass(AuditableEvent.class);
        verify(events).publishEvent(event.capture());
        return event.getValue();
    }
}
