package com.lifeledger.passport;

import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Access grants and both passport views, including the hand-over to M3's ownership transfer.
 *
 * <p>The public endpoints are called as a logged-in stranger here: until M1's SecurityConfig
 * marks {@code /api/v1/passport/*} and {@code /api/v1/categories} as permitAll, Spring Boot's
 * default security requires a login for every request.
 */
class PassportApiTest extends AbstractIntegrationTest {

    private TestUser owner;
    private TestUser buyer;
    private Long productId;
    private String publicCode;

    @BeforeEach
    void setUp() {
        owner = data.user("SELLER");
        buyer = data.user("BUYER");
        productId = data.product(owner.id());
        publicCode = jdbc.queryForObject("SELECT public_code FROM products WHERE id = ?", String.class, productId);
    }

    // ---- access grants ----------------------------------------------------------------------

    @Test
    void grant_toBuyer_defaults30Days_andListShowsActive() throws Exception {
        mockMvc.perform(post("/api/v1/products/{id}/access-grants", productId).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("granteeEmail", buyer.email().toUpperCase()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.grantee.id").value(buyer.id()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        Instant expires = jdbc.queryForObject("SELECT expires_at FROM product_access_grants WHERE product_id = ?",
                java.sql.Timestamp.class, productId).toInstant();
        assertThat(expires).isBetween(Instant.now().plus(29, ChronoUnit.DAYS), Instant.now().plus(31, ChronoUnit.DAYS));

        mockMvc.perform(get("/api/v1/products/{id}/access-grants", productId).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].grantee.email").value(buyer.email()));
    }

    @Test
    void grant_errors() throws Exception {
        // not a buyer
        grantAs(owner, data.user("SELLER").email()).andExpect(status().isBadRequest());
        // yourself
        TestUser sellerBuyer = data.user("SELLER", "BUYER");
        Long own = data.product(sellerBuyer.id());
        mockMvc.perform(post("/api/v1/products/{id}/access-grants", own).with(as(sellerBuyer))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("granteeEmail", sellerBuyer.email()))))
                .andExpect(status().isBadRequest());
        // unknown email
        grantAs(owner, "nobody-" + System.nanoTime() + "@example.com").andExpect(status().isNotFound());
        // not the owner
        grantAs(data.user("SELLER"), buyer.email()).andExpect(status().isForbidden());
        // too long
        mockMvc.perform(post("/api/v1/products/{id}/access-grants", productId).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("granteeEmail", buyer.email(),
                                "expiresAt", Instant.now().plus(400, ChronoUnit.DAYS).toString()))))
                .andExpect(status().isBadRequest());
        // twice
        grantAs(owner, buyer.email()).andExpect(status().isCreated());
        grantAs(owner, buyer.email()).andExpect(status().isConflict());
    }

    @Test
    void revoke_endsFullAccess_andSecondRevokeIs409() throws Exception {
        Long grantId = data.accessGrant(productId, buyer.id());
        mockMvc.perform(get("/api/v1/passport/{code}/full", publicCode).with(as(buyer))).andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/products/{id}/access-grants/{gid}", productId, grantId).with(as(owner)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/passport/{code}/full", publicCode).with(as(buyer))).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/products/{id}/access-grants/{gid}", productId, grantId).with(as(owner)))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/products/{id}/access-grants", productId).with(as(owner)))
                .andExpect(jsonPath("$[0].status").value("REVOKED"));
    }

    // ---- public passport --------------------------------------------------------------------

    @Test
    void publicView_hidesSerialAndOwner_countsOnlyNonVoidedRecords() throws Exception {
        Long shop = data.repairShop(data.user("REPAIR_SHOP").id(), "APPROVED");
        serviceRecord(shop, "2026-03-01", false);
        serviceRecord(shop, "2026-06-15", false);
        serviceRecord(shop, "2026-07-01", true);
        data.warranty(productId, "Dell Care", LocalDate.now().minusDays(10), LocalDate.now().plusYears(1));

        mockMvc.perform(get("/api/v1/passport/{code}", publicCode.toLowerCase()).with(as(data.user("BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicCode").value(publicCode))
                .andExpect(jsonPath("$.brand").value("Dell"))
                .andExpect(jsonPath("$.category.code").value("LAPTOP"))
                .andExpect(jsonPath("$.verifiedServiceCount").value(2))
                .andExpect(jsonPath("$.serviceDates", contains("2026-06-15", "2026-03-01")))
                .andExpect(jsonPath("$.lastServiceDate").value("2026-06-15"))
                .andExpect(jsonPath("$.underWarranty").value(true))
                .andExpect(jsonPath("$.labels", containsInAnyOrder(
                        "VERIFIED_SERVICE_HISTORY", "HAS_VOIDED_RECORDS", "UNDER_WARRANTY")))
                .andExpect(jsonPath("$.serialNumber").doesNotExist())
                .andExpect(jsonPath("$.ownerId").doesNotExist())
                .andExpect(jsonPath("$.owner").doesNotExist());
    }

    @Test
    void publicView_newProduct_hasNoServiceHistoryLabel_unknownCode404() throws Exception {
        mockMvc.perform(get("/api/v1/passport/{code}", publicCode).with(as(buyer)))
                .andExpect(jsonPath("$.verifiedServiceCount").value(0))
                .andExpect(jsonPath("$.labels", contains("NO_SERVICE_HISTORY")));
        mockMvc.perform(get("/api/v1/passport/{code}", "LLNOPE000000").with(as(buyer)))
                .andExpect(status().isNotFound());
    }

    // ---- full passport ----------------------------------------------------------------------

    @Test
    void fullView_forOwnerGranteeAdmin_includesEverything_strangers403() throws Exception {
        Long shop = data.repairShop(data.user("REPAIR_SHOP").id(), "APPROVED");
        serviceRecord(shop, "2026-03-01", false);
        data.warranty(productId, "Dell Care", LocalDate.of(2025, 1, 15), LocalDate.of(2027, 1, 15));
        data.accessGrant(productId, buyer.id());

        mockMvc.perform(get("/api/v1/passport/{code}/full", publicCode).with(as(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product.serialNumber").exists())
                .andExpect(jsonPath("$.owner.id").value(owner.id()))
                .andExpect(jsonPath("$.owner.name").value(owner.name()))
                .andExpect(jsonPath("$.warranties", hasSize(1)))
                .andExpect(jsonPath("$.serviceRecords", hasSize(1)))
                .andExpect(jsonPath("$.serviceRecords[0].description").value("Work 2026-03-01"))
                .andExpect(jsonPath("$.ownershipHistory[0].owner.id").value(owner.id()))
                .andExpect(jsonPath("$.timeline").isArray());
        mockMvc.perform(get("/api/v1/passport/{code}/full", publicCode).with(as(owner))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/passport/{code}/full", publicCode).with(as(data.user("ADMIN"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/passport/{code}/full", publicCode).with(as(data.user("BUYER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void fullView_expiredGrant_returns403() throws Exception {
        jdbc.update("""
                INSERT INTO product_access_grants (product_id, grantee_id, expires_at)
                VALUES (?, ?, now() - INTERVAL '1 minute')""", productId, buyer.id());

        mockMvc.perform(get("/api/v1/passport/{code}/full", publicCode).with(as(buyer)))
                .andExpect(status().isForbidden());
    }

    // ---- integration with M3's ownership transfer ------------------------------------------

    @Test
    void completedTransfer_changesOwnerAndRevokesGrants_throughM2Services() throws Exception {
        TestUser recipient = data.user("BUYER");
        data.accessGrant(productId, buyer.id());

        String body = mockMvc.perform(post("/api/v1/ownership-transfers").with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("productId", productId, "recipientEmail", recipient.email()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long transferId = objectMapper.readTree(body).get("id").asLong();
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/accept", transferId).with(as(recipient)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/complete", transferId).with(as(owner)))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT owner_id FROM products WHERE id = ?", Long.class, productId))
                .isEqualTo(recipient.id());
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM product_access_grants WHERE product_id = ? AND revoked_at IS NULL",
                Integer.class, productId)).isZero();
        mockMvc.perform(get("/api/v1/passport/{code}/full", publicCode).with(as(buyer))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/products/{id}", productId).with(as(owner))).andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------------------------------

    private org.springframework.test.web.servlet.ResultActions grantAs(TestUser actor, String email) throws Exception {
        return mockMvc.perform(post("/api/v1/products/{id}/access-grants", productId).with(as(actor))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("granteeEmail", email))));
    }

    private void serviceRecord(Long shopId, String date, boolean voided) {
        jdbc.update("""
                INSERT INTO service_records (product_id, repair_shop_id, service_date, service_type, description,
                                             voided, void_reason)
                VALUES (?, ?, ?::date, 'REPAIR', ?, ?, ?)""",
                productId, shopId, date, "Work " + date, voided, voided ? "Wrong product" : null);
    }
}
