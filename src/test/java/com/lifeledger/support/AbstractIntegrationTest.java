package com.lifeledger.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifeledger.TestcontainersConfiguration;
import com.lifeledger.common.security.AuthenticatedUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Set;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/**
 * Base class for full-stack integration tests: the whole Spring context, real PostgreSQL 16
 * (Testcontainers, Flyway-migrated) and {@link MockMvc} with the real security filter chain.
 *
 * <p>Every subclass shares one cached application context and therefore one database
 * container, so the suite starts PostgreSQL once. Tests do not roll back; build your data
 * with {@link #data} (unique emails and codes per call) so tests never collide.
 *
 * <pre>{@code
 * class ProductApiIT extends AbstractIntegrationTest {
 *     @Test
 *     void getProduct_asOwner_returns200() throws Exception {
 *         TestUser seller = data.user("SELLER");
 *         Long productId = data.product(seller.id());
 *
 *         mockMvc.perform(get("/api/v1/products/{id}", productId).with(as(seller)))
 *                .andExpect(status().isOk());
 *     }
 * }
 * }</pre>
 *
 * <p>{@link #as(TestUser)} logs the request in with an {@link AuthenticatedUser} principal, the
 * same principal M1's JWT filter creates, and adds a CSRF token so it works both before and
 * after the JWT security config exists.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, IntegrationTestData.class})
public abstract class AbstractIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected IntegrationTestData data;

    /** Authenticates the request as {@code user} (roles become ROLE_* authorities). */
    protected static RequestPostProcessor as(TestUser user) {
        return as(user.id(), user.email(), user.roles());
    }

    protected static RequestPostProcessor as(Long id, String email, Set<String> roles) {
        AuthenticatedUser principal = new AuthenticatedUser(id, email, roles);
        var authorities = principal.roles().stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
        var token = new UsernamePasswordAuthenticationToken(principal, null, authorities);
        return request -> csrf().postProcessRequest(authentication(token).postProcessRequest(request));
    }

    /** Serialises a request body to JSON. */
    protected String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}
