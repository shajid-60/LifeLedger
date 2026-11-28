package com.lifeledger.admin;

import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Account management and the audit log, as an ADMIN. */
class AdminApiTest extends AbstractIntegrationTest {

    private TestUser admin;

    @BeforeEach
    void setUp() {
        admin = data.user("ADMIN");
    }

    @Test
    void listUsers_searchAndRoleFilter() throws Exception {
        TestUser seller = data.user("SELLER", "BUYER");

        mockMvc.perform(get("/api/v1/admin/users").param("search", seller.email().toUpperCase()).with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].roles", contains("BUYER", "SELLER")))
                .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist());
        mockMvc.perform(get("/api/v1/admin/users").param("role", "ADMIN").param("size", "500").with(as(admin)))
                .andExpect(jsonPath("$.content[*].roles", everyItem(hasItem("ADMIN"))))
                .andExpect(jsonPath("$.content[*].id", hasItem(admin.id().intValue())));
    }

    @Test
    void disableAndEnableUser_butNotYourself() throws Exception {
        TestUser buyer = data.user("BUYER");

        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", buyer.id()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("enabled", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        assertThat(jdbc.queryForObject("SELECT enabled FROM users WHERE id = ?", Boolean.class, buyer.id())).isFalse();

        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", buyer.id()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("enabled", true))))
                .andExpect(jsonPath("$.enabled").value(true));
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", admin.id()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("enabled", false))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", 999_999_999).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("enabled", false))))
                .andExpect(status().isNotFound());
    }

    @Test
    void replaceRoles_keepsRepairShopAsIs_andProtectsOwnAdmin() throws Exception {
        TestUser shopManager = data.user("BUYER", "REPAIR_SHOP");
        TestUser buyer = data.user("BUYER");

        mockMvc.perform(put("/api/v1/admin/users/{id}/roles", shopManager.id()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("roles", List.of("SELLER")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", contains("REPAIR_SHOP", "SELLER")));
        mockMvc.perform(put("/api/v1/admin/users/{id}/roles", buyer.id()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("roles", List.of("BUYER", "REPAIR_SHOP")))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/admin/users/{id}/roles", admin.id()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("roles", List.of("SELLER")))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/admin/users/{id}/roles", buyer.id()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("roles", List.of()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void auditLog_recordsCommittedChangesFromOtherModules_withFilters() throws Exception {
        TestUser seller = data.user("SELLER");
        Instant before = Instant.now().minusSeconds(1);
        String body = mockMvc.perform(post("/api/v1/products").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("categoryCode", "LAPTOP", "brand", "Lenovo", "model", "T14",
                                "serialNumber", "PF" + com.lifeledger.support.IntegrationTestData.unique()
                                        .toUpperCase() + "1"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long productId = objectMapper.readTree(body).get("id").asLong();

        mockMvc.perform(get("/api/v1/admin/audit-events").with(as(admin))
                        .param("entityType", "product").param("entityId", String.valueOf(productId))
                        .param("from", before.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].action").value("PRODUCT_REGISTERED"))
                .andExpect(jsonPath("$.content[0].actorId").value(seller.id()))
                .andExpect(jsonPath("$.content[0].actorEmail").value(seller.email()))
                .andExpect(jsonPath("$.content[0].details.category").value("LAPTOP"));
        mockMvc.perform(get("/api/v1/admin/audit-events").with(as(admin))
                        .param("actorId", String.valueOf(seller.id())).param("action", "product_registered"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void auditLog_failedRequestLeavesNoRow() throws Exception {
        TestUser seller = data.user("SELLER");
        Long productId = data.product(seller.id());
        data.productStatus(productId, "ARCHIVED");

        mockMvc.perform(put("/api/v1/products/{id}", productId).with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("serialNumber", "ABC123456", "brand", "Dell", "model", "X"))))
                .andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE entity_type = 'Product' AND entity_id = ?",
                Integer.class, productId)).isZero();
    }

    @Test
    void auditLog_storesEventsFromReadOnlyTransactions_likeLogin() throws Exception {
        String email = "audit-" + System.nanoTime() + "@example.com";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "A", "email", email, "password", "Secret123", "role", "BUYER"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", "Secret123"))))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForList("""
                SELECT e.action FROM audit_events e JOIN users u ON u.id = e.actor_id
                WHERE u.email = ? ORDER BY e.id""", String.class, email))
                .containsExactly("USER_REGISTERED", "USER_LOGGED_IN");
    }
}
