package com.lifeledger.warranty;

import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WarrantyApiTest extends AbstractIntegrationTest {

    private TestUser owner;
    private Long productId;

    @BeforeEach
    void setUp() {
        owner = data.user("SELLER");
        productId = data.product(owner.id());
    }

    @Test
    void create_byOwner_returns201_activeFlagFollowsToday() throws Exception {
        LocalDate today = LocalDate.now();

        mockMvc.perform(post("/api/v1/products/{id}/warranties", productId).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body("Dell Premium Care", today.minusMonths(1), today.plusYears(2)))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        matchesPattern(".*/api/v1/products/" + productId + "/warranties/\\d+$")))
                .andExpect(jsonPath("$.provider").value("Dell Premium Care"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void create_endNotAfterStart_returns400() throws Exception {
        LocalDate day = LocalDate.of(2026, 1, 1);

        mockMvc.perform(post("/api/v1/products/{id}/warranties", productId).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(json(body("X", day, day))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.endAfterStart").exists());
    }

    @Test
    void create_byNonOwner_returns403() throws Exception {
        mockMvc.perform(post("/api/v1/products/{id}/warranties", productId).with(as(data.user("SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body("X", LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)))))
                .andExpect(status().isForbidden());
    }

    @Test
    void list_ownerShareHolderAdmin_200_stranger_403() throws Exception {
        data.warranty(productId, "Old", LocalDate.of(2020, 1, 1), LocalDate.of(2021, 1, 1));
        data.warranty(productId, "New", LocalDate.of(2025, 1, 1), LocalDate.of(2028, 1, 1));
        TestUser buyer = data.user("BUYER");
        data.accessGrant(productId, buyer.id());

        mockMvc.perform(get("/api/v1/products/{id}/warranties", productId).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].provider").value("New"))
                .andExpect(jsonPath("$[1].active").value(false));
        mockMvc.perform(get("/api/v1/products/{id}/warranties", productId).with(as(buyer))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/{id}/warranties", productId).with(as(data.user("ADMIN"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/{id}/warranties", productId).with(as(data.user("BUYER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void update_and_delete_byOwner() throws Exception {
        Long warrantyId = data.warranty(productId, "Dell Care", LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1));

        mockMvc.perform(put("/api/v1/products/{id}/warranties/{wid}", productId, warrantyId).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body("Dell Care Plus", LocalDate.of(2025, 1, 1), LocalDate.of(2028, 1, 1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("Dell Care Plus"))
                .andExpect(jsonPath("$.endDate").value("2028-01-01"));

        mockMvc.perform(delete("/api/v1/products/{id}/warranties/{wid}", productId, warrantyId).with(as(owner)))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM warranties WHERE id = ?", Integer.class, warrantyId))
                .isZero();
    }

    @Test
    void warrantyOfAnotherProduct_returns404() throws Exception {
        Long otherProduct = data.product(owner.id());
        Long warrantyId = data.warranty(otherProduct, "X", LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1));

        mockMvc.perform(delete("/api/v1/products/{id}/warranties/{wid}", productId, warrantyId).with(as(owner)))
                .andExpect(status().isNotFound());
    }

    @Test
    void archivedProduct_warrantiesAreReadOnly() throws Exception {
        data.productStatus(productId, "ARCHIVED");

        mockMvc.perform(post("/api/v1/products/{id}/warranties", productId).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body("X", LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1)))))
                .andExpect(status().isConflict());
    }

    private static Map<String, Object> body(String provider, LocalDate start, LocalDate end) {
        Map<String, Object> body = new HashMap<>();
        body.put("provider", provider);
        body.put("startDate", start.toString());
        body.put("endDate", end.toString());
        body.put("terms", "Parts and labour");
        return body;
    }
}
