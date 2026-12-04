package com.lifeledger.auth.security;

import com.lifeledger.auth.repository.RevokedTokenRepository;
import com.lifeledger.user.repository.UserRepository;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Stateless JWT security for the REST API.
 *
 * <ul>
 *   <li>Public: register and login, categories, the limited public passport, approved repair
 *       shops, Swagger UI and the health/info/Prometheus actuator endpoints.</li>
 *   <li>{@code /api/v1/admin/**}: ADMIN only.</li>
 *   <li>Everything else needs a valid token.</li>
 * </ul>
 * Role checks happen at three levels: these URL rules, method-level {@code @PreAuthorize} on
 * role-specific endpoints (e.g. only a SELLER registers a product, only REPAIR_SHOP adds service
 * records), and ownership rules (owner, approved shop, grant holder) in the services, which read
 * the caller from {@code CurrentUserProvider}.
 *
 * <p>No sessions, so no CSRF protection is needed: the browser never sends the token on its own.
 */
@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwt,
                                                   RevokedTokenRepository revokedTokens, UserRepository users,
                                                   ProblemDetailSecurityHandler problems) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login").permitAll()
                        // "/passport/*" is one path segment: the public view, never ".../full"
                        .requestMatchers(HttpMethod.GET, "/api/v1/categories", "/api/v1/passport/*",
                                "/api/v1/repair-shops", "/api/v1/repair-shops/*").permitAll()
                        // The website's static files; its pages call the API with the user's token (WebsiteConfig)
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/passport/*", "/assets/**",
                                "/favicon.svg").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .addFilterBefore(new JwtAuthenticationFilter(jwt, revokedTokens, users),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
