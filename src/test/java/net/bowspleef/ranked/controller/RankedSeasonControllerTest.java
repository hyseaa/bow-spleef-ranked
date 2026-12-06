package net.bowspleef.ranked.controller;

import net.bowspleef.ranked.dto.RankedSeasonRequest;
import net.bowspleef.ranked.dto.RankedSeasonResponse;
import net.bowspleef.ranked.dto.SeasonExport;
import net.bowspleef.ranked.dto.SeasonExportResponse;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
import net.bowspleef.ranked.model.RatingAlgorithm;
import net.bowspleef.ranked.service.RankedSeasonService;
import net.bowspleef.ranked.service.SeasonExportService;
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
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** REQ-001-10: every season returned by the API carries its rating algorithm. */
@WebMvcTest(value = RankedSeasonController.class, excludeAutoConfiguration = {
        DataSourceAutoConfiguration.class,
        MybatisAutoConfiguration.class,
        org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class,
        org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration.class
})
class RankedSeasonControllerTest {

    private static final RankedSeasonResponse CLASSIC = new RankedSeasonResponse(
            1L, "Season 1", OffsetDateTime.parse("2026-04-14T20:00:00Z"), OffsetDateTime.parse("2026-07-10T20:00:00Z"),
            "bowspleef_1v1", false, RatingAlgorithm.CLASSIC_ELO);
    private static final RankedSeasonResponse OPENSKILL = new RankedSeasonResponse(
            2L, "Season 2", OffsetDateTime.parse("2026-07-16T20:00:00Z"), null,
            "bowspleef_1v1", true, RatingAlgorithm.OPENSKILL);

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RankedSeasonService rankedSeasonService;

    @MockBean
    private SeasonExportService seasonExportService;

    @Test
    void list_exposesRatingAlgorithm_REQ_001_10() throws Exception {
        when(rankedSeasonService.getAllSeasons()).thenReturn(List.of(OPENSKILL, CLASSIC));

        mockMvc.perform(get("/api/v1/ranked-seasons"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ratingAlgorithm").value("OPENSKILL"))
                .andExpect(jsonPath("$[1].ratingAlgorithm").value("CLASSIC_ELO"));
    }

    @Test
    void get_exposesRatingAlgorithm_REQ_001_10() throws Exception {
        when(rankedSeasonService.getSeason(1L)).thenReturn(CLASSIC);

        mockMvc.perform(get("/api/v1/ranked-seasons/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ratingAlgorithm").value("CLASSIC_ELO"));
    }

    @Test
    void create_exposesRatingAlgorithm_REQ_001_10() throws Exception {
        when(rankedSeasonService.createSeason(any(RankedSeasonRequest.class))).thenReturn(OPENSKILL);

        mockMvc.perform(post("/api/v1/ranked-seasons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Season 2\",\"gameType\":\"bowspleef_1v1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ratingAlgorithm").value("OPENSKILL"));
    }

    @Test
    void deactivate_exposesRatingAlgorithm_REQ_001_10() throws Exception {
        when(rankedSeasonService.deactivateSeason(1L)).thenReturn(CLASSIC);

        mockMvc.perform(post("/api/v1/ranked-seasons/1/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ratingAlgorithm").value("CLASSIC_ELO"));
    }

    @Test
    void export_isAJsonAttachment_REQ_054_01_REQ_054_03() throws Exception {
        UUID alice = UUID.fromString("00000000-0000-0000-0000-00000000000a");
        SeasonExportResponse body = new SeasonExportResponse(
                Map.of("1", "http://localhost/schemas/match-stats/1.json"),
                List.of(new SeasonExportResponse.Match(1714L, OffsetDateTime.parse("2026-11-15T16:09:11Z"), List.of(
                        new SeasonExportResponse.Team(1, List.of(new SeasonExportResponse.Player(alice, "Alice",
                                new SeasonExportResponse.Info(1000, 1034, 34, Map.of("arrows_shot", 247)))))))),
                List.of(new SeasonExportResponse.Elo(alice, "Alice", 1034)));
        when(seasonExportService.export(3L)).thenReturn(new SeasonExport("season-3-season-3.json", body));

        mockMvc.perform(get("/api/v1/ranked-seasons/3/matches/export"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"season-3-season-3.json\""))
                .andExpect(jsonPath("$.formatVersion").value(1))
                .andExpect(jsonPath("$.statsSchemas.1").value("http://localhost/schemas/match-stats/1.json"))
                .andExpect(jsonPath("$.matches[0].id").value(1714))
                .andExpect(jsonPath("$.matches[0].playedAt").value("2026-11-15T16:09:11Z"))
                .andExpect(jsonPath("$.matches[0].teams[0].score").value(1))
                .andExpect(jsonPath("$.matches[0].teams[0].players[0].uuid").value(alice.toString()))
                .andExpect(jsonPath("$.matches[0].teams[0].players[0].name").value("Alice"))
                .andExpect(jsonPath("$.matches[0].teams[0].players[0].info.eloBefore").value(1000))
                .andExpect(jsonPath("$.matches[0].teams[0].players[0].info.eloAfter").value(1034))
                .andExpect(jsonPath("$.matches[0].teams[0].players[0].info.eloChange").value(34))
                .andExpect(jsonPath("$.matches[0].teams[0].players[0].info.stats.arrows_shot").value(247))
                .andExpect(jsonPath("$.elos[0].uuid").value(alice.toString()))
                .andExpect(jsonPath("$.elos[0].name").value("Alice"))
                .andExpect(jsonPath("$.elos[0].elo").value(1034));
    }

    @Test
    void export_unknownSeasonIs404_REQ_054_08() throws Exception {
        when(seasonExportService.export(9L)).thenThrow(new RankedSeasonNotFoundException(9L));

        mockMvc.perform(get("/api/v1/ranked-seasons/9/matches/export"))
                .andExpect(status().isNotFound());
    }
}
