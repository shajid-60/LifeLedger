package com.lifeledger.ownership;

import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Ownership transfers, history and timeline end to end against PostgreSQL.
 */
class OwnershipApiTest extends AbstractIntegrationTest {

    private TestUser seller;
    private TestUser buyer;
    private Long productId;

    @BeforeEach
    void setUp() {
        seller = data.user("SELLER");
        buyer = data.user("BUYER");
        productId = data.product(seller.id());
    }

    @Test
    void fullTransfer_initiateAcceptComplete_movesOwnershipInOneTransaction() throws Exception {
        TestUser oldGrantee = data.user("BUYER");
        data.accessGrant(productId, oldGrantee.id());

        long transferId = initiate(seller, buyer.email());
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/accept", transferId).with(as(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.acceptedAt").isNotEmpty());
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/complete", transferId).with(as(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        // product owner changed
        assertThat(jdbc.queryForObject("SELECT owner_id FROM products WHERE id = ?", Long.class, productId))
                .isEqualTo(buyer.id());
        // access grants revoked
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM product_access_grants WHERE product_id = ? AND revoked_at IS NULL""",
                Integer.class, productId)).isZero();
        // recipient can now sell it on
        assertThat(jdbc.queryForList("""
                SELECT r.name FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = ?""",
                String.class, buyer.id())).contains("SELLER");

        // history: buyer current, seller closed
        mockMvc.perform(get("/api/v1/products/{id}/ownership-history", productId).with(as(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].owner.id").value(buyer.id()))
                .andExpect(jsonPath("$[0].ownedTo").doesNotExist())
                .andExpect(jsonPath("$[1].owner.id").value(seller.id()))
                .andExpect(jsonPath("$[1].ownedTo").isNotEmpty());

        // old owner and old grantee lost access
        mockMvc.perform(get("/api/v1/products/{id}/ownership-history", productId).with(as(seller)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/products/{id}/timeline", productId).with(as(oldGrantee)))
                .andExpect(status().isForbidden());
    }

    @Test
    void completeWhilePending_returns409WithStateMessage() throws Exception {
        long transferId = initiate(seller, buyer.email());

        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/complete", transferId).with(as(seller)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cannot complete a transfer in state PENDING"));
    }

    @Test
    void initiate_errors_403_400_404_409() throws Exception {
        TestUser stranger = data.user("SELLER");

        // not the owner
        mockMvc.perform(post("/api/v1/ownership-transfers").with(as(stranger))
                        .contentType(MediaType.APPLICATION_JSON).content(transferBody(buyer.email())))
                .andExpect(status().isForbidden());
        // to self
        mockMvc.perform(post("/api/v1/ownership-transfers").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON).content(transferBody(seller.email())))
                .andExpect(status().isBadRequest());
        // unknown email
        mockMvc.perform(post("/api/v1/ownership-transfers").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON).content(transferBody("nobody-x@example.com")))
                .andExpect(status().isNotFound());
        // invalid email
        mockMvc.perform(post("/api/v1/ownership-transfers").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON).content(transferBody("not-an-email")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.recipientEmail").exists());
        // second open transfer
        initiate(seller, buyer.email());
        mockMvc.perform(post("/api/v1/ownership-transfers").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON).content(transferBody(data.user("BUYER").email())))
                .andExpect(status().isConflict());
    }

    @Test
    void reject_byRecipient_thenNewTransferAllowed() throws Exception {
        long transferId = initiate(seller, buyer.email());

        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/accept", transferId).with(as(seller)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/reject", transferId).with(as(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/accept", transferId).with(as(buyer)))
                .andExpect(status().isConflict());

        initiate(seller, buyer.email()); // the closed transfer no longer blocks a new one
    }

    @Test
    void cancel_afterAccept_bySender_returns200_andOwnerUnchanged() throws Exception {
        long transferId = initiate(seller, buyer.email());
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/accept", transferId).with(as(buyer)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/cancel", transferId).with(as(buyer)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/cancel", transferId).with(as(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(jdbc.queryForObject("SELECT owner_id FROM products WHERE id = ?", Long.class, productId))
                .isEqualTo(seller.id());
    }

    @Test
    void list_incomingAndOutgoing_showOnlyOwnTransfers() throws Exception {
        long transferId = initiate(seller, buyer.email());

        mockMvc.perform(get("/api/v1/ownership-transfers").param("direction", "incoming").with(as(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem((int) transferId)))
                .andExpect(jsonPath("$.content[0].fromUser.name").value(seller.name()));
        mockMvc.perform(get("/api/v1/ownership-transfers").param("direction", "outgoing").with(as(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/v1/ownership-transfers").param("direction", "sideways").with(as(buyer)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/ownership-transfers/{id}", transferId).with(as(data.user("BUYER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void timeline_mergesRegistrationServiceTransferAndWarranty_newestFirst() throws Exception {
        TestUser shopManager = data.user("REPAIR_SHOP");
        data.repairShop(shopManager.id(), "APPROVED");
        Long warrantyId = data.warranty(productId, "Dell Care", LocalDate.of(2025, 1, 15), LocalDate.of(2027, 1, 15));
        mockMvc.perform(post("/api/v1/products/{id}/service-records", productId)
                        .with(as(shopManager)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("serviceDate", LocalDate.now().minusDays(2).toString(),
                                "serviceType", "MAINTENANCE", "description", "Cleaned fan", "parts", List.of()))))
                .andExpect(status().isCreated());
        long transferId = initiate(seller, buyer.email());
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/accept", transferId).with(as(buyer)));
        mockMvc.perform(post("/api/v1/ownership-transfers/{id}/complete", transferId).with(as(seller)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/products/{id}/timeline", productId).with(as(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].type").value("OWNERSHIP"))
                .andExpect(jsonPath("$[0].title").value("Ownership transferred to " + buyer.name()))
                .andExpect(jsonPath("$[0].refId").value(transferId))
                .andExpect(jsonPath("$[*].type", hasItem("SERVICE")))
                .andExpect(jsonPath("$[?(@.type == 'SERVICE')].voided", hasItem(false)))
                .andExpect(jsonPath("$[?(@.type == 'WARRANTY')].refId", hasItem(warrantyId.intValue())));
    }

    @Test
    void history_withoutInitialRow_showsCurrentOwnerSinceRegistration() throws Exception {
        mockMvc.perform(get("/api/v1/products/{id}/ownership-history", productId).with(as(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].owner.name").value(seller.name()));
    }

    @Test
    void history_and_timeline_forbiddenForStranger_allowedForAdmin() throws Exception {
        TestUser stranger = data.user("BUYER");
        TestUser admin = data.user("ADMIN");

        mockMvc.perform(get("/api/v1/products/{id}/timeline", productId).with(as(stranger)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/products/{id}/timeline", productId).with(as(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/{id}/ownership-history", 999_999).with(as(admin)))
                .andExpect(status().isNotFound());
    }

    private long initiate(TestUser from, String recipientEmail) throws Exception {
        String body = mockMvc.perform(post("/api/v1/ownership-transfers").with(as(from))
                        .contentType(MediaType.APPLICATION_JSON).content(transferBody(recipientEmail)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("http://localhost/api/v1/ownership-transfers/")))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    private String transferBody(String recipientEmail) throws Exception {
        return json(Map.of("productId", productId, "recipientEmail", recipientEmail));
    }
}
