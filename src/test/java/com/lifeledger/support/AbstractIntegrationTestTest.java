package com.lifeledger.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks the shared integration-test base itself: context, database helpers and MockMvc.
 */
class AbstractIntegrationTestTest extends AbstractIntegrationTest {

    @Test
    void user_insertsUserWithRequestedRoles() {
        TestUser user = data.user("SELLER", "BUYER");

        var roles = jdbc.queryForList("""
                SELECT r.name FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = ?""",
                String.class, user.id());
        assertThat(roles).containsExactlyInAnyOrder("SELLER", "BUYER");
    }

    @Test
    void product_and_repairShop_insertRowsWithUniqueValues() {
        TestUser owner = data.user("SELLER");

        Long first = data.product(owner.id());
        Long second = data.product(owner.id(), "DESKTOP");
        Long shop = data.repairShop(data.user("REPAIR_SHOP").id(), "APPROVED");

        assertThat(first).isNotEqualTo(second);
        assertThat(jdbc.queryForObject("SELECT status FROM repair_shops WHERE id = ?", String.class, shop))
                .isEqualTo("APPROVED");
    }

    @Test
    void mockMvc_healthEndpoint_isUp() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
