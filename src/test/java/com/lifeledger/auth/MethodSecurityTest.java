package com.lifeledger.auth;

import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Method-level security ({@code @PreAuthorize}): the wrong role is turned away with 403 before
 * the service runs, as RFC 7807 ProblemDetail.
 */
class MethodSecurityTest extends AbstractIntegrationTest {

    @Test
    void onlySellerRegistersProducts() throws Exception {
        mockMvc.perform(post("/api/v1/products").with(as(data.user("BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("categoryCode", "LAPTOP", "serialNumber", "ABC123456",
                                "brand", "Dell", "model", "XPS"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void onlyRepairShopAddsServiceRecords() throws Exception {
        Long productId = data.product(data.user("SELLER").id());

        mockMvc.perform(post("/api/v1/products/{id}/service-records", productId).with(as(data.user("SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("serviceDate", "2026-11-01", "serviceType", "REPAIR",
                                "description", "Fan", "parts", List.of()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyRepairShopOrAdminAddsParts() throws Exception {
        mockMvc.perform(post("/api/v1/parts").with(as(data.user("BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Fan", "partNumber", "FAN-1", "kind", "COOLING"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlySellerOrBuyerAppliesForShop_onlyAdminSuspends() throws Exception {
        TestUser repairOnly = data.user("REPAIR_SHOP");

        mockMvc.perform(post("/api/v1/repair-shops").with(as(repairOnly))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "X", "address", "Y", "licenceNo", "LIC-MS-1"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/repair-shops/{id}", 1).with(as(data.user("SELLER"))))
                .andExpect(status().isForbidden());
    }
}
