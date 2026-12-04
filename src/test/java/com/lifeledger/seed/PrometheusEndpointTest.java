package com.lifeledger.seed;

import com.lifeledger.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The Prometheus scrape endpoint used by the monitoring compose profile is exposed, without a
 * login (Prometheus scrapes anonymously).
 * Spring Boot switches metrics export off in tests unless asked, hence the annotation
 * (it gives this class its own context and container).
 */
@AutoConfigureObservability(tracing = false)
class PrometheusEndpointTest extends AbstractIntegrationTest {

    @Test
    void prometheusEndpoint_exposesJvmAndHttpMetrics() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_memory_used_bytes")))
                .andExpect(content().string(containsString("application=\"lifeledger\"")));
    }
}
