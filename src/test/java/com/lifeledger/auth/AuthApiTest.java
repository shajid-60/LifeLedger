package com.lifeledger.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.IntegrationTestData;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The real login flow: register → login → call with the bearer token → logout. These tests use
 * actual JWTs instead of {@code as(user)}, so they exercise the JWT filter itself.
 */
class AuthApiTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Secret123";

    @Test
    void register_createsSellerWithHashedPassword() throws Exception {
        String email = email();

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(register("  Seller One ", email.toUpperCase(), PASSWORD, "SELLER"))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/api/v1/auth/me")))
                .andExpect(jsonPath("$.name").value("Seller One"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.roles", contains("SELLER")))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, email);
        assertThat(hash).startsWith("$2").doesNotContain(PASSWORD);
    }

    @Test
    void register_errors() throws Exception {
        String email = email();
        registerUser(email, "BUYER");

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(register("X", email, PASSWORD, "BUYER"))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(register("X", email(), PASSWORD, "ADMIN"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(register("", "not-an-email", "short", "SELLER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(register("X", email(), "lettersonly", "SELLER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value(org.hamcrest.Matchers.containsString("digit")));
    }

    @Test
    void login_returnsBearerToken_thatWorksOnProtectedEndpoints() throws Exception {
        String email = email();
        registerUser(email, "SELLER");

        JsonNode login = login(email, PASSWORD);
        assertThat(login.get("tokenType").asText()).isEqualTo("Bearer");
        assertThat(login.get("expiresIn").asLong()).isBetween(3500L, 3600L);
        assertThat(login.get("user").get("email").asText()).isEqualTo(email);

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.roles", contains("SELLER")));
        // A SELLER can register a product with the token (end to end through M2)
        mockMvc.perform(post("/api/v1/products").header(HttpHeaders.AUTHORIZATION, bearer(login))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("categoryCode", "LAPTOP", "brand", "Dell", "model", "XPS 13",
                                "serialNumber", "SN" + IntegrationTestData.unique().toUpperCase() + "9"))))
                .andExpect(status().isCreated());
    }

    @Test
    void login_failures_401_disabledAccount_403() throws Exception {
        String email = email();
        registerUser(email, "BUYER");

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", "Wrong1234"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email(), "password", PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));

        jdbc.update("UPDATE users SET enabled = FALSE WHERE email = ?", email);
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isForbidden());
    }

    @Test
    void disablingUser_locksOutExistingToken() throws Exception {
        String email = email();
        registerUser(email, "BUYER");
        String token = bearer(login(email, PASSWORD));

        jdbc.update("UPDATE users SET enabled = FALSE WHERE email = ?", email);

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void roleGrantedLater_appliesWithoutNewLogin() throws Exception {
        String email = email();
        registerUser(email, "BUYER");
        String token = bearer(login(email, PASSWORD));
        jdbc.update("""
                INSERT INTO user_roles (user_id, role_id)
                SELECT u.id, r.id FROM users u, roles r WHERE u.email = ? AND r.name = 'SELLER'""", email);

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.roles", contains("BUYER", "SELLER")));
    }

    @Test
    void logout_revokesToken() throws Exception {
        String email = email();
        registerUser(email, "BUYER");
        String token = bearer(login(email, PASSWORD));

        mockMvc.perform(post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void updateMe_changesNameAndPassword_withCurrentPassword() throws Exception {
        String email = email();
        registerUser(email, "BUYER");
        String token = bearer(login(email, PASSWORD));

        mockMvc.perform(put("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "New Name", "newPassword", "Another456"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPasswordGiven").exists());
        mockMvc.perform(put("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "New Name", "currentPassword", "Wrong999",
                                "newPassword", "Another456"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "New Name", "currentPassword", PASSWORD,
                                "newPassword", "Another456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Name"));

        login(email, "Another456");
    }

    @Test
    void demoSeedAccounts_canLogIn() throws Exception {
        // Same BCrypt hash as db/seed/R__m3_demo_seed.sql (password Demo@1234)
        String email = email();
        jdbc.update("""
                INSERT INTO users (name, email, password_hash)
                VALUES ('Seed Copy', ?, '$2a$10$a2HiTA6qLjRiCnVhjRJj5.1Kj0Dy5vUombwrj0Lz1u1X3El7WqigC')""", email);

        login(email, "Demo@1234");
    }

    // ---------------------------------------------------------------------------------------

    private static String email() {
        return "auth-" + IntegrationTestData.unique() + "@example.com";
    }

    private void registerUser(String email, String role) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(register("Test User", email, PASSWORD, role))))
                .andExpect(status().isCreated());
    }

    private JsonNode login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private static String bearer(JsonNode login) {
        return "Bearer " + login.get("accessToken").asText();
    }

    private static Map<String, Object> register(String name, String email, String password, String role) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("email", email);
        body.put("password", password);
        body.put("role", role);
        return body;
    }
}
