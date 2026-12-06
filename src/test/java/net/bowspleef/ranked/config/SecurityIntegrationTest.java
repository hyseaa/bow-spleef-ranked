package net.bowspleef.ranked.config;

import net.bowspleef.ranked.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The API key protects everything except Swagger, the health probe (KI-18), the deployment info (spec 039) and the
 * JSON Schemas of the match stats (spec 067).
 */
@AutoConfigureMockMvc
class SecurityIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Value("${api.key}")
    private String apiKey;

    @Test
    void healthIsOpenSoThatAContainerHealthCheckNeedsNoKey_KI_18() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void otherActuatorEndpointsStayBehindTheKey_KI_18() throws Exception {
        mockMvc.perform(get("/actuator/env")).andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator/metrics")).andExpect(status().isForbidden());
    }

    @Test
    void infoNeedsNoKeySoThatTheDeploymentCanReadIt_REQ_039_10() throws Exception {
        // the test configuration does not expose info (404); the point here is that the key is not asked for (no 403).
        // Exposed with its content in the prod profile: ProdProfileIntegrationTest
        mockMvc.perform(get("/actuator/info"))
                .andExpect(result -> assertNotEquals(403, result.getResponse().getStatus()));
    }

    @Test
    void theApiStillNeedsTheKey() throws Exception {
        mockMvc.perform(get("/api/v1/game-types")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/game-types").header("X-Api-Key", apiKey)).andExpect(status().isOk());
    }

    @Test
    void theSchemasOfTheMatchStatsNeedNoKey_REQ_067_06() throws Exception {
        byte[] file;
        try (var in = getClass().getResourceAsStream("/schemas/match-stats/3.json")) {
            file = in.readAllBytes();
        }
        mockMvc.perform(get("/schemas/match-stats/3.json"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/schema+json"))
                .andExpect(content().bytes(file));
        mockMvc.perform(get("/schemas/match-stats/1.json")).andExpect(status().isOk());
    }

    @Test
    void anUnknownSchemaIsNotFound_REQ_067_06() throws Exception {
        mockMvc.perform(get("/schemas/match-stats/99.json")).andExpect(status().isNotFound());
        mockMvc.perform(get("/schemas/match-stats/0.json")).andExpect(status().isNotFound());
        mockMvc.perform(get("/schemas/match-stats/abc.json")).andExpect(status().isNotFound());
    }
}
