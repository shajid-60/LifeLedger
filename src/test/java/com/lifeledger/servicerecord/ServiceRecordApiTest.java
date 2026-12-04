package com.lifeledger.servicerecord;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Service-record endpoints end to end: HTTP → security → service → PostgreSQL.
 */
class ServiceRecordApiTest extends AbstractIntegrationTest {

    private TestUser owner;
    private TestUser shopManager;
    private Long shopId;
    private Long productId;
    private Long batteryId;

    @BeforeEach
    void setUp() {
        owner = data.user("SELLER");
        shopManager = data.user("REPAIR_SHOP");
        shopId = data.repairShop(shopManager.id(), "APPROVED");
        productId = data.product(owner.id());
        batteryId = data.part("Battery 56Wh");
    }

    @Test
    void create_byApprovedShop_returns201WithLocationAndParts() throws Exception {
        mockMvc.perform(post("/api/v1/products/{id}/service-records", productId)
                        .with(as(shopManager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body(List.of(Map.of("partId", batteryId, "quantity", 1, "genuine", true))))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/service-records/" + lastRecordId())))
                .andExpect(jsonPath("$.productId").value(productId))
                .andExpect(jsonPath("$.repairShop.id").value(shopId))
                .andExpect(jsonPath("$.serviceType").value("REPAIR"))
                .andExpect(jsonPath("$.cost").value(4500.00))
                .andExpect(jsonPath("$.parts[0].name").value("Battery 56Wh"))
                .andExpect(jsonPath("$.parts[0].quantity").value(1))
                .andExpect(jsonPath("$.voided").value(false))
                .andExpect(jsonPath("$.editableUntil").isNotEmpty());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM service_record_parts WHERE service_record_id = ?",
                Integer.class, lastRecordId())).isEqualTo(1);
    }

    @Test
    void create_byShopThatIsNotApproved_returns403() throws Exception {
        TestUser pendingManager = data.user("SELLER");
        data.repairShop(pendingManager.id(), "PENDING");

        mockMvc.perform(post("/api/v1/products/{id}/service-records", productId)
                        .with(as(pendingManager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body(List.of()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void create_withInvalidBody_returns400WithFieldErrors() throws Exception {
        Map<String, Object> invalid = Map.of(
                "serviceDate", LocalDate.now().plusDays(3).toString(),
                "serviceType", "REPAIR",
                "description", "",
                "cost", -1);

        mockMvc.perform(post("/api/v1/products/{id}/service-records", productId)
                        .with(as(shopManager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.serviceDate").exists())
                .andExpect(jsonPath("$.errors.description").exists())
                .andExpect(jsonPath("$.errors.cost").exists());
    }

    @Test
    void create_forArchivedProduct_returns409_andUnknownProduct_returns404() throws Exception {
        data.productStatus(productId, "ARCHIVED");

        mockMvc.perform(post("/api/v1/products/{id}/service-records", productId)
                        .with(as(shopManager)).contentType(MediaType.APPLICATION_JSON).content(json(body(List.of()))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/products/{id}/service-records", 999_999)
                        .with(as(shopManager)).contentType(MediaType.APPLICATION_JSON).content(json(body(List.of()))))
                .andExpect(status().isNotFound());
    }

    @Test
    void list_byOwnerAndGrantee_returns200_byStranger_returns403() throws Exception {
        createRecord();
        TestUser grantee = data.user("BUYER");
        data.accessGrant(productId, grantee.id());
        TestUser stranger = data.user("BUYER");

        mockMvc.perform(get("/api/v1/products/{id}/service-records", productId).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].repairShop.id").value(shopId));
        mockMvc.perform(get("/api/v1/products/{id}/service-records", productId).with(as(grantee)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/{id}/service-records", productId).with(as(stranger)))
                .andExpect(status().isForbidden());
    }

    @Test
    void listOwnShop_returnsOnlyThisShopsRecords_othersGet403() throws Exception {
        createRecord();
        TestUser otherManager = data.user("REPAIR_SHOP");
        data.repairShop(otherManager.id(), "APPROVED");

        mockMvc.perform(get("/api/v1/service-records").with(as(shopManager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].productId").value(productId))
                .andExpect(jsonPath("$.content[0].repairShop.id").value(shopId));
        mockMvc.perform(get("/api/v1/service-records").with(as(otherManager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/v1/service-records").with(as(owner)))
                .andExpect(status().isForbidden());
    }

    @Test
    void list_withoutLogin_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/products/{id}/service-records", productId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void update_byCreatingShopWithin24h_replacesParts() throws Exception {
        long recordId = createRecord();
        Long fanId = data.part("Cooling fan");

        mockMvc.perform(put("/api/v1/service-records/{id}", recordId)
                        .with(as(shopManager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body(List.of(
                                Map.of("partId", batteryId, "quantity", 2, "genuine", false),
                                Map.of("partId", fanId, "quantity", 1))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts.length()").value(2))
                .andExpect(jsonPath("$.parts[?(@.partId == " + batteryId + ")].quantity").value(2));
    }

    @Test
    void update_after24h_returns409_andByOtherShop_returns403() throws Exception {
        long recordId = createRecord();
        TestUser otherManager = data.user("REPAIR_SHOP");
        data.repairShop(otherManager.id(), "APPROVED");

        mockMvc.perform(put("/api/v1/service-records/{id}", recordId)
                        .with(as(otherManager)).contentType(MediaType.APPLICATION_JSON).content(json(body(List.of()))))
                .andExpect(status().isForbidden());

        jdbc.update("UPDATE service_records SET created_at = now() - INTERVAL '25 hours' WHERE id = ?", recordId);
        mockMvc.perform(put("/api/v1/service-records/{id}", recordId)
                        .with(as(shopManager)).contentType(MediaType.APPLICATION_JSON).content(json(body(List.of()))))
                .andExpect(status().isConflict());
    }

    @Test
    void delete_voidsWithReason_recordStaysVisibleWithLabel() throws Exception {
        long recordId = createRecord();

        mockMvc.perform(delete("/api/v1/service-records/{id}", recordId)
                        .with(as(shopManager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Entered on the wrong product"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/service-records/{id}", recordId).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voided").value(true))
                .andExpect(jsonPath("$.voidReason").value("Entered on the wrong product"));

        mockMvc.perform(delete("/api/v1/service-records/{id}", recordId)
                        .with(as(shopManager)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "again"))))
                .andExpect(status().isConflict());
    }

    @Test
    void delete_withoutReason_returns400() throws Exception {
        long recordId = createRecord();

        mockMvc.perform(delete("/api/v1/service-records/{id}", recordId)
                        .with(as(shopManager)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void parts_createAndList_duplicateNumberIs409_buyerIs403() throws Exception {
        String partNumber = "SSD-" + System.nanoTime();
        Map<String, String> part = Map.of("name", "NVMe SSD 512GB", "partNumber", partNumber, "kind", "storage");

        mockMvc.perform(post("/api/v1/parts").with(as(shopManager))
                        .contentType(MediaType.APPLICATION_JSON).content(json(part)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.kind").value("STORAGE"));
        mockMvc.perform(post("/api/v1/parts").with(as(shopManager))
                        .contentType(MediaType.APPLICATION_JSON).content(json(part)))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/parts").with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(json(part)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/parts").param("search", partNumber).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].partNumber").value(partNumber));
    }

    private long createRecord() throws Exception {
        String response = mockMvc.perform(post("/api/v1/products/{id}/service-records", productId)
                        .with(as(shopManager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body(List.of(Map.of("partId", batteryId, "quantity", 1))))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        return node.get("id").asLong();
    }

    private long lastRecordId() {
        return jdbc.queryForObject("SELECT max(id) FROM service_records WHERE product_id = ?", Long.class, productId);
    }

    private static Map<String, Object> body(List<Map<String, Object>> parts) {
        return Map.of(
                "serviceDate", LocalDate.now().minusDays(1).toString(),
                "serviceType", "REPAIR",
                "description", "Replaced battery and cleaned fan",
                "cost", 4500.00,
                "evidenceUrl", "https://example.com/invoice-123.pdf",
                "parts", parts);
    }
}
