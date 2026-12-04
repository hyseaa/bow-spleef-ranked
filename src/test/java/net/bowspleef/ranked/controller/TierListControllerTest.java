package net.bowspleef.ranked.controller;

import net.bowspleef.ranked.dto.TierListResponse;
import net.bowspleef.ranked.dto.TierListRow;
import net.bowspleef.ranked.exception.TierListNotFoundException;
import net.bowspleef.ranked.service.TierListService;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.autoconfigure.MybatisAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 056: the two endpoints of the tier lists. */
@WebMvcTest(value = TierListController.class, excludeAutoConfiguration = {
        DataSourceAutoConfiguration.class,
        MybatisAutoConfiguration.class,
        org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class,
        org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration.class
})
class TierListControllerTest {

    private static final String URL = "/api/v1/tier-lists";
    private static final UUID A = UUID.fromString("00b518d2-d4c3-467f-84c4-52d8c77759d3");

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TierListService service;

    @Test
    void postKeepsTheTierListAndAnswersItsCode_REQ_056_12() throws Exception {
        when(service.create(any())).thenReturn(new TierListResponse("7KQ2XM", "Best", "42",
                List.of(new TierListRow("S", "#ff7f7f", List.of(A))), OffsetDateTime.now()));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name": "Best", "authorDiscordId": "42",
                         "rows": [{"label": "S", "color": "#ff7f7f", "items": ["00b518d2-d4c3-467f-84c4-52d8c77759d3"]}]}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("7KQ2XM"))
                .andExpect(jsonPath("$.rows[0].items[0]").value(A.toString()));
    }

    @Test
    void aBadTierListIsRefused_REQ_056_12() throws Exception {
        for (String body : List.of(
                "{\"name\": \" \", \"authorDiscordId\": \"42\", \"rows\": [{\"label\": \"S\", \"color\": \"#ff7f7f\", \"items\": []}]}",
                "{\"name\": \"Best\", \"authorDiscordId\": \"42\", \"rows\": []}",
                "{\"name\": \"Best\", \"authorDiscordId\": \"42\", \"rows\": [{\"label\": \"S\", \"color\": \"red\", \"items\": []}]}",
                "{\"name\": \"Best\", \"authorDiscordId\": \"me\", \"rows\": [{\"label\": \"S\", \"color\": \"#ff7f7f\", \"items\": []}]}")) {
            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        verifyNoInteractions(service);
    }

    @Test
    void anUnknownCodeIs404_REQ_056_12() throws Exception {
        when(service.get("ZZZZZZ")).thenThrow(new TierListNotFoundException("ZZZZZZ"));

        mockMvc.perform(get(URL + "/ZZZZZZ"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TIER_LIST_NOT_FOUND"));
    }
}
