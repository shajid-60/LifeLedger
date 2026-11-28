package com.lifeledger.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.IntegrationTestData;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Product and category endpoints end to end: HTTP → security → service → PostgreSQL.
 */
class ProductApiTest extends AbstractIntegrationTest {

    private TestUser seller;

    @BeforeEach
    void setUp() {
        seller = data.user("SELLER");
    }

    @Test
    void categories_listsLaptopAndDesktop() throws Exception {
        mockMvc.perform(get("/api/v1/categories").with(as(data.user("BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code").value(org.hamcrest.Matchers.containsInAnyOrder("LAPTOP", "DESKTOP")));
    }

    @Test
    void register_asSeller_returns201WithPublicCode_andOpensOwnershipHistory() throws Exception {
        String serial = serial();

        JsonNode body = readJson(mockMvc.perform(post("/api/v1/products").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request("laptop", serial.toLowerCase(), "Dell", "2025-01-15"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.publicCode").value(matchesPattern("^LL[0-9A-Z]{10}$")))
                .andExpect(jsonPath("$.category.code").value("LAPTOP"))
                .andExpect(jsonPath("$.serialNumber").value(serial))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.ownerId").value(seller.id()))
                .andReturn().getResponse().getContentAsString());
        long id = body.get("id").asLong();

        assertThat(jdbc.queryForObject("SELECT owner_id FROM ownership_history WHERE product_id = ? AND owned_to IS NULL",
                Long.class, id)).isEqualTo(seller.id());
        assertThat(jdbc.queryForObject("SELECT created_by FROM products WHERE id = ?", String.class, id))
                .isEqualTo(seller.email());
    }

    @Test
    void register_setsLocationHeader() throws Exception {
        mockMvc.perform(post("/api/v1/products").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request("DESKTOP", serial(), "HP", null))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/api/v1/products/\\d+$")));
    }

    @Test
    void register_asBuyerOnly_returns403() throws Exception {
        mockMvc.perform(post("/api/v1/products").with(as(data.user("BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request("LAPTOP", serial(), "Dell", null))))
                .andExpect(status().isForbidden());
    }

    @Test
    void register_breakingLaptopStrategy_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/products").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request("LAPTOP", "NODIGITS", "Dell", "1999-05-01"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("at least one digit")))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("before 2000-01-01")));
    }

    @Test
    void register_withMissingFieldsAndFutureDate_returns400WithFieldErrors() throws Exception {
        Map<String, Object> invalid = request("LAPTOP", "", "", LocalDate.now().plusDays(5).toString());

        mockMvc.perform(post("/api/v1/products").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON).content(json(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.serialNumber").exists())
                .andExpect(jsonPath("$.errors.brand").exists())
                .andExpect(jsonPath("$.errors.purchaseDate").exists());
    }

    @Test
    void register_unknownCategory_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/products").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON).content(json(request("PHONE", serial(), "Apple", null))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void register_sameBrandAndSerialTwice_returns409() throws Exception {
        String serial = serial();
        register("LAPTOP", serial, "Lenovo");

        mockMvc.perform(post("/api/v1/products").with(as(data.user("SELLER")))
                        .contentType(MediaType.APPLICATION_JSON).content(json(request("LAPTOP", serial, "LENOVO", null))))
                .andExpect(status().isConflict());
    }

    @Test
    void list_returnsOnlyOwnProducts_withSearchAndCategoryFilters() throws Exception {
        register("LAPTOP", serial(), "Asus");
        long desktopId = register("DESKTOP", serial(), "Acer");
        register("LAPTOP", serial(), "Asus"); // two Asus laptops
        long someoneElses = data.product(data.user("SELLER").id());

        mockMvc.perform(get("/api/v1/products").with(as(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(get("/api/v1/products").param("category", "desktop").with(as(seller)))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(desktopId));
        mockMvc.perform(get("/api/v1/products").param("search", "asu").with(as(seller)))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/v1/products").param("search", "%").with(as(seller)))
                .andExpect(jsonPath("$.totalElements").value(0));
        assertThat(someoneElses).isPositive();
    }

    @Test
    void get_byOwnerAndAdmin_200_byOthers_403_missing_404() throws Exception {
        long id = register("LAPTOP", serial(), "Dell");

        mockMvc.perform(get("/api/v1/products/{id}", id).with(as(seller))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/{id}", id).with(as(data.user("ADMIN")))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/{id}", id).with(as(data.user("SELLER")))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/products/{id}", 999_999_999).with(as(seller))).andExpect(status().isNotFound());
    }

    @Test
    void update_revalidatesAndSaves() throws Exception {
        long id = register("LAPTOP", serial(), "Dell");
        String newSerial = serial();

        mockMvc.perform(put("/api/v1/products/{id}", id).with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("serialNumber", newSerial, "brand", "Dell", "model", "XPS 15",
                                "purchaseDate", "2025-02-01"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("XPS 15"))
                .andExpect(jsonPath("$.serialNumber").value(newSerial));

        mockMvc.perform(put("/api/v1/products/{id}", id).with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("serialNumber", "SHORT", "brand", "Dell", "model", "XPS 15"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void delete_withoutHistory_removesRow() throws Exception {
        long id = register("LAPTOP", serial(), "Dell");

        mockMvc.perform(delete("/api/v1/products/{id}", id).with(as(seller))).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM products WHERE id = ?", Integer.class, id)).isZero();
    }

    @Test
    void delete_withServiceRecord_archivesInstead_andArchivedIsReadOnly() throws Exception {
        long id = register("LAPTOP", serial(), "Dell");
        Long shop = data.repairShop(data.user("REPAIR_SHOP").id(), "APPROVED");
        jdbc.update("""
                INSERT INTO service_records (product_id, repair_shop_id, service_date, service_type, description)
                VALUES (?, ?, DATE '2026-01-10', 'REPAIR', 'Fan replaced')""", id, shop);

        mockMvc.perform(delete("/api/v1/products/{id}", id).with(as(seller))).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT status FROM products WHERE id = ?", String.class, id)).isEqualTo("ARCHIVED");
        mockMvc.perform(put("/api/v1/products/{id}", id).with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("serialNumber", serial(), "brand", "Dell", "model", "XPS"))))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/api/v1/products/{id}", id).with(as(seller))).andExpect(status().isConflict());
    }

    @Test
    void delete_byAdminWhoIsNotOwner_returns403() throws Exception {
        long id = register("LAPTOP", serial(), "Dell");

        mockMvc.perform(delete("/api/v1/products/{id}", id).with(as(data.user("ADMIN"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void qr_forOwner_isPngOfPublicPassportUrl_othersGet403() throws Exception {
        long id = register("LAPTOP", serial(), "Dell");

        byte[] png = mockMvc.perform(get("/api/v1/products/{id}/qr", id).with(as(seller)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(png).startsWith(0x89, 'P', 'N', 'G');

        mockMvc.perform(get("/api/v1/products/{id}/qr", id).with(as(data.user("BUYER"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void location_ofRegisteredProduct_pointsAtGet() throws Exception {
        String location = mockMvc.perform(post("/api/v1/products").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request("LAPTOP", serial(), "Dell", null))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(get(location).with(as(seller))).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------------------------------

    /** A valid serial for both categories: letters and digits, 11 characters, unique. */
    static String serial() {
        return "SN" + IntegrationTestData.unique().toUpperCase() + "7";
    }

    private long register(String category, String serial, String brand) throws Exception {
        String response = mockMvc.perform(post("/api/v1/products").with(as(seller))
                        .contentType(MediaType.APPLICATION_JSON).content(json(request(category, serial, brand, null))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return readJson(response).get("id").asLong();
    }

    private static Map<String, Object> request(String category, String serial, String brand, String purchaseDate) {
        Map<String, Object> body = new HashMap<>();
        body.put("categoryCode", category);
        body.put("serialNumber", serial);
        body.put("brand", brand);
        body.put("model", "Model " + IntegrationTestData.unique());
        body.put("purchaseDate", purchaseDate);
        return body;
    }

    private JsonNode readJson(String body) throws Exception {
        return objectMapper.readTree(body);
    }
}
