package com.lifeledger.auth.security;

import com.lifeledger.auth.repository.RevokedTokenRepository;
import com.lifeledger.auth.security.JwtService.TokenClaims;
import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * One link of the security filter chain (Chain of Responsibility): turns a valid
 * {@code Authorization: Bearer <jwt>} header into an {@link AuthenticatedUser} principal.
 *
 * <p>The token must have a good signature, not be expired and not be revoked (logout). The user
 * is re-read from the database so a disabled account is locked out at once and role changes
 * (e.g. REPAIR_SHOP after approval) apply without logging in again. Any problem leaves the
 * request anonymous; the authorization rules then answer 401 for protected endpoints.
 *
 * <p>Not a Spring bean on purpose: as a bean, Spring Boot would also register it as a plain
 * servlet filter and it would run twice.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Request attribute holding the {@link TokenClaims} of the current request, used by logout. */
    public static final String TOKEN_CLAIMS = "lifeledger.jwt.claims";
    private static final String BEARER = "Bearer ";

    private final JwtService jwt;
    private final RevokedTokenRepository revokedTokens;
    private final UserRepository users;

    public JwtAuthenticationFilter(JwtService jwt, RevokedTokenRepository revokedTokens, UserRepository users) {
        this.jwt = jwt;
        this.revokedTokens = revokedTokens;
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            authenticate(header.substring(BEARER.length()).trim(), request);
        }
        chain.doFilter(request, response);
    }

    private void authenticate(String token, HttpServletRequest request) {
        Optional<TokenClaims> parsed = jwt.parse(token);
        if (parsed.isEmpty() || revokedTokens.existsByJti(parsed.get().jti())) {
            return;
        }
        TokenClaims claims = parsed.get();
        Optional<User> user = users.findById(claims.userId()).filter(User::isEnabled);
        if (user.isEmpty()) {
            return;
        }
        AuthenticatedUser principal = new AuthenticatedUser(user.get().getId(), user.get().getEmail(),
                user.get().roleNames());
        List<SimpleGrantedAuthority> authorities = principal.roles().stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
        var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        request.setAttribute(TOKEN_CLAIMS, claims);
    }
}
