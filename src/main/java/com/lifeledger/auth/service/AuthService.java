package com.lifeledger.auth.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.auth.domain.RevokedToken;
import com.lifeledger.auth.dto.LoginRequest;
import com.lifeledger.auth.dto.ProfileResponse;
import com.lifeledger.auth.dto.RegisterRequest;
import com.lifeledger.auth.dto.TokenResponse;
import com.lifeledger.auth.dto.UpdateProfileRequest;
import com.lifeledger.auth.repository.RevokedTokenRepository;
import com.lifeledger.auth.security.JwtService;
import com.lifeledger.auth.security.JwtService.IssuedToken;
import com.lifeledger.auth.security.JwtService.TokenClaims;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.user.domain.Role;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.repository.RoleRepository;
import com.lifeledger.user.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Registration, login, logout and the caller's own profile.
 */
@Service
@Transactional(readOnly = true)
public class AuthService {

    static final String ENTITY = "User";

    private final UserRepository users;
    private final RoleRepository roles;
    private final RevokedTokenRepository revokedTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwt;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    /** Compared against when the email is unknown, so both failures take as long (no user enumeration). */
    private final String dummyHash;

    public AuthService(UserRepository users, RoleRepository roles, RevokedTokenRepository revokedTokens,
                       PasswordEncoder passwordEncoder, JwtService jwt, CurrentUserProvider currentUser,
                       ApplicationEventPublisher events, Clock clock) {
        this.users = users;
        this.roles = roles;
        this.revokedTokens = revokedTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwt = jwt;
        this.currentUser = currentUser;
        this.events = events;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("not-a-real-password-0");
    }

    @Transactional
    public ProfileResponse register(RegisterRequest request) {
        String email = normalise(request.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with email " + email + " already exists");
        }
        RoleName roleName = RoleName.valueOf(request.role().name());
        Role role = roles.findByName(roleName)
                .orElseThrow(() -> new IllegalStateException("Role " + roleName + " is missing (Flyway V2)"));

        User user = users.saveAndFlush(new User(request.name().trim(), email,
                passwordEncoder.encode(request.password()), role));
        events.publishEvent(AuditableEvent.of(user.getId(), "USER_REGISTERED", ENTITY, user.getId(),
                Map.of("role", roleName.name())));
        return ProfileResponse.of(user);
    }

    /**
     * @throws BadCredentialsException (401) for an unknown email or a wrong password
     * @throws DisabledException       (403) if the password is right but the account is disabled
     */
    public TokenResponse login(LoginRequest request) {
        Optional<User> found = users.findByEmailIgnoreCase(normalise(request.email()));
        String hash = found.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (found.isEmpty() || !passwordMatches) {
            throw new BadCredentialsException("Invalid email or password");
        }
        User user = found.get();
        if (!user.isEnabled()) {
            throw new DisabledException("Account is disabled");
        }

        IssuedToken token = jwt.issue(user.getId(), user.getEmail(), user.roleNames());
        long expiresIn = Duration.between(clock.instant(), token.expiresAt()).toSeconds();
        events.publishEvent(AuditableEvent.of(user.getId(), "USER_LOGGED_IN", ENTITY, user.getId(), Map.of()));
        return new TokenResponse(token.token(), "Bearer", expiresIn, token.expiresAt(), ProfileResponse.of(user));
    }

    /** Revokes the token of the current request; it is rejected from now on. */
    @Transactional
    public void logout(TokenClaims claims) {
        if (claims == null) {
            throw new AuthenticationCredentialsNotFoundException("No bearer token");
        }
        if (!revokedTokens.existsByJti(claims.jti())) {
            revokedTokens.save(new RevokedToken(claims.jti(), claims.expiresAt(), clock.instant()));
        }
        events.publishEvent(AuditableEvent.of(claims.userId(), "USER_LOGGED_OUT", ENTITY, claims.userId(), Map.of()));
    }

    public ProfileResponse me() {
        return ProfileResponse.of(loadCurrent());
    }

    @Transactional
    public ProfileResponse updateMe(UpdateProfileRequest request) {
        User user = loadCurrent();
        user.rename(request.name().trim());
        if (request.changesPassword()) {
            if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
                throw new BusinessRuleException("Current password is incorrect");
            }
            user.changePasswordHash(passwordEncoder.encode(request.newPassword()));
        }
        users.flush();
        events.publishEvent(AuditableEvent.of(user.getId(), "PROFILE_UPDATED", ENTITY, user.getId(),
                Map.of("passwordChanged", request.changesPassword())));
        return ProfileResponse.of(user);
    }

    /** Deletes revoked-token rows whose tokens have expired anyway; runs hourly. */
    @Transactional
    public int purgeExpiredRevocations() {
        return revokedTokens.deleteExpired(clock.instant());
    }

    private User loadCurrent() {
        Long id = currentUser.currentUserId();
        return users.findById(id)
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("User " + id + " no longer exists"));
    }

    private static String normalise(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
