package com.lifeledger.auth;

import com.lifeledger.support.AbstractIntegrationTest;
import com.lifeledger.support.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Which URLs are public and what anonymous or wrong-role callers get.
 */
class SecurityRulesTest extends AbstractIntegrationTest {

    @Test
    void publicEndpoints_workWithoutLogin() throws Exception {
        Long productId = data.product(data.user("SELLER").id());
        String code = jdbc.queryForObject("SELECT public_code FROM products WHERE id = ?", String.class, productId);

        mockMvc.perform(get("/api/v1/categories")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/passport/{code}", code)).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        // /actuator/prometheus without login: PrometheusEndpointTest (needs metrics export on)
    }

    @Test
    void rootUrl_redirectsToSwaggerUiWithoutLogin() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "/swagger-ui/index.html"));
    }

    @Test
    void fullPassportAndOtherApis_needLogin_401AsProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/passport/{code}/full", "LLANYTHING00"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.instance").value("/api/v1/passport/LLANYTHING00/full"));
        mockMvc.perform(get("/api/v1/products")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/parts")).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidBearerToken_isTreatedAsAnonymous() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
        // On a public endpoint a bad token does not block the request
        mockMvc.perform(get("/api/v1/categories").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isOk());
    }

    @Test
    void adminArea_forbiddenForOtherRoles() throws Exception {
        TestUser seller = data.user("SELLER");

        mockMvc.perform(get("/api/v1/admin/users").with(as(seller)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mockMvc.perform(get("/api/v1/admin/users")).andExpect(status().isUnauthorized());
    }

    @Test
    void noCsrfNeeded_forTokenAuthenticatedPosts() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"Whatever1\"}"))
                .andExpect(status().isUnauthorized());
    }
}
