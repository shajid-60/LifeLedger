package com.lifeledger.repairshop;

import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.IntegrationTestData;
import com.lifeledger.support.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Repair-shop application, public directory and the admin review, end to end, including the
 * effect on M3: only an approved shop's manager can add service records.
 */
class RepairShopApiTest extends AbstractIntegrationTest {

    private TestUser applicant;
    private TestUser admin;

    @BeforeEach
    void setUp() {
        applicant = data.user("BUYER");
        admin = data.user("ADMIN");
    }

    @Test
    void apply_createsPendingShop_visibleOnlyToManager() throws Exception {
        String licence = licence();

        long id = apply(applicant, "FixIt " + licence, licence)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.managerId").value(applicant.id()))
                .andExpect(jsonPath("$.licenceNo").value(licence.toUpperCase()))
                .andReturnId();

        mockMvc.perform(get("/api/v1/repair-shops/me").with(as(applicant)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        mockMvc.perform(get("/api/v1/repair-shops/{id}", id)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/repair-shops")).andExpect(jsonPath("$.content[*].id", not(hasItem((int) id))));
    }

    @Test
    void apply_errors() throws Exception {
        String licence = licence();
        apply(applicant, "First", licence).andExpect(status().isCreated());

        apply(applicant, "Second", licence()).andExpect(status().isConflict());           // one shop per user
        apply(data.user("SELLER"), "Copy", licence.toLowerCase()).andExpect(status().isConflict()); // same licence
        apply(data.user("ADMIN"), "Admin shop", licence()).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/repair-shops").with(as(applicant))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", ""))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/repair-shops").contentType(MediaType.APPLICATION_JSON)
                        .content(json(body("Anon", licence()))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void approve_grantsRepairShopRole_letsManagerAddServiceRecords_suspendTakesItAway() throws Exception {
        long shopId = apply(applicant, "FixIt", licence()).andReturnId();
        Long productId = data.product(data.user("SELLER").id());

        mockMvc.perform(post("/api/v1/admin/repair-shops/{id}/approve", shopId).with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approvedBy").value(admin.id()));
        assertThat(roles(applicant.id())).contains("REPAIR_SHOP", "BUYER");

        // Public now
        mockMvc.perform(get("/api/v1/repair-shops/{id}", shopId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerId").doesNotExist());
        // M3: the approved manager can add a service record
        TestUser manager = withRoles(applicant, "BUYER", "REPAIR_SHOP");
        addServiceRecord(manager, productId).andExpect(status().isCreated());

        mockMvc.perform(delete("/api/v1/repair-shops/{id}", shopId).with(as(admin)))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT status FROM repair_shops WHERE id = ?", String.class, shopId))
                .isEqualTo("SUSPENDED");
        assertThat(roles(applicant.id())).containsExactly("BUYER");
        addServiceRecord(manager, productId).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/repair-shops/{id}", shopId).with(as(admin))).andExpect(status().isConflict());
    }

    @Test
    void reject_withReason_thenReapply() throws Exception {
        long shopId = apply(applicant, "Shaky Shop", licence()).andReturnId();

        mockMvc.perform(post("/api/v1/admin/repair-shops/{id}/reject", shopId).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("reason", "Licence not valid"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(post("/api/v1/admin/repair-shops/{id}/approve", shopId).with(as(admin)))
                .andExpect(status().isConflict());

        apply(applicant, "Better Shop", licence())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(shopId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.name").value("Better Shop"));
        assertThat(jdbc.queryForObject("""
                SELECT details->>'reason' FROM audit_events
                WHERE action = 'REPAIR_SHOP_REJECTED' AND entity_id = ?""", String.class, shopId))
                .isEqualTo("Licence not valid");
    }

    @Test
    void adminQueue_filtersByStatus_nonAdmin403() throws Exception {
        long pending = apply(applicant, "Queue Shop", licence()).andReturnId();

        mockMvc.perform(get("/api/v1/admin/repair-shops").param("status", "PENDING").param("size", "500")
                        .with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem((int) pending)))
                .andExpect(jsonPath("$.content[*].status", not(hasItem("APPROVED"))));
        mockMvc.perform(get("/api/v1/admin/repair-shops").with(as(applicant))).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/repair-shops/{id}", pending).with(as(applicant)))
                .andExpect(status().isForbidden());
    }

    @Test
    void update_byManagerOnly() throws Exception {
        long shopId = apply(applicant, "Old Name", licence()).andReturnId();

        mockMvc.perform(put("/api/v1/repair-shops/{id}", shopId).with(as(applicant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "New Name", "address", "Jessore"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Name"))
                .andExpect(jsonPath("$.address").value("Jessore"));
        mockMvc.perform(put("/api/v1/repair-shops/{id}", shopId).with(as(data.user("BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Hijack", "address", "X"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicList_searchesApprovedShops() throws Exception {
        String token = IntegrationTestData.unique();
        Long approved = data.repairShop(data.user("BUYER").id(), "APPROVED");
        jdbc.update("UPDATE repair_shops SET name = ? WHERE id = ?", "Zeta " + token, approved);

        mockMvc.perform(get("/api/v1/repair-shops").param("search", token.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(approved));
    }

    // ---------------------------------------------------------------------------------------

    private static String licence() {
        return "lic-" + IntegrationTestData.unique();
    }

    private static Map<String, Object> body(String name, String licence) {
        return Map.of("name", name, "address", "12 KDA Avenue, Khulna", "licenceNo", licence);
    }

    private IdResult apply(TestUser user, String name, String licence) throws Exception {
        return new IdResult(mockMvc.perform(post("/api/v1/repair-shops").with(as(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body(name, licence)))));
    }

    private ResultActions addServiceRecord(TestUser manager, Long productId) throws Exception {
        return mockMvc.perform(post("/api/v1/products/{id}/service-records", productId).with(as(manager))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("serviceDate", "2026-11-01", "serviceType", "INSPECTION",
                        "description", "Full check", "parts", List.of()))));
    }

    private List<String> roles(Long userId) {
        return jdbc.queryForList("""
                SELECT r.name FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE ur.user_id = ? ORDER BY r.name""", String.class, userId);
    }

    private static TestUser withRoles(TestUser user, String... roles) {
        return new TestUser(user.id(), user.name(), user.email(), java.util.Set.of(roles));
    }

    /** ResultActions plus a shortcut for reading "$.id". */
    private final class IdResult {
        private final ResultActions actions;

        IdResult(ResultActions actions) {
            this.actions = actions;
        }

        IdResult andExpect(org.springframework.test.web.servlet.ResultMatcher matcher) throws Exception {
            actions.andExpect(matcher);
            return this;
        }

        long andReturnId() throws Exception {
            return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString()).get("id").asLong();
        }
    }
}
