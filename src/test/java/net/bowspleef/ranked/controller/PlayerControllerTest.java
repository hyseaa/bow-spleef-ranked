package net.bowspleef.ranked.controller;

import net.bowspleef.ranked.dto.HeadToHeadMatchResponse;
import net.bowspleef.ranked.dto.HeadToHeadResponse;
import net.bowspleef.ranked.dto.HeadToHeadSummaryResponse;
import net.bowspleef.ranked.dto.LeaderboardEntryResponse;
import net.bowspleef.ranked.dto.PlayerSearchResponse;
import net.bowspleef.ranked.dto.PlayerSummaryResponse;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
import net.bowspleef.ranked.dto.PageResponse;
import net.bowspleef.ranked.dto.PlayerResponse;
import net.bowspleef.ranked.exception.PlayerNotFoundException;
import net.bowspleef.ranked.service.MatchService;
import net.bowspleef.ranked.service.PlayerService;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.autoconfigure.MybatisAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = PlayerController.class, excludeAutoConfiguration = {
        DataSourceAutoConfiguration.class,
        MybatisAutoConfiguration.class,
        org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class,
        org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration.class
})
class PlayerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PlayerService playerService;
    @MockBean
    private MatchService matchService;

    @Test
    void upsertPlayer_returns200() throws Exception {
        UUID uuid = UUID.randomUUID();
        when(playerService.upsertPlayer(uuid)).thenReturn(new PlayerResponse(uuid, "Notch"));

        mockMvc.perform(put("/api/v1/players/" + uuid))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Notch"));
    }

    @Test
    void getPlayer_found_returns200() throws Exception {
        UUID uuid = UUID.randomUUID();
        when(playerService.getPlayer(uuid)).thenReturn(new PlayerResponse(uuid, "Notch"));

        mockMvc.perform(get("/api/v1/players/" + uuid))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Notch"));
    }

    @Test
    void getPlayer_notFound_returns404() throws Exception {
        UUID uuid = UUID.randomUUID();
        when(playerService.getPlayer(uuid)).thenThrow(new PlayerNotFoundException(uuid));

        mockMvc.perform(get("/api/v1/players/" + uuid))
                .andExpect(status().isNotFound());
    }

    @Test
    void getLeaderboard_returnsPage() throws Exception {
        UUID uuid = UUID.randomUUID();
        PageResponse<LeaderboardEntryResponse> page = PageResponse.of(
                List.of(new LeaderboardEntryResponse(uuid, "Notch", 1200, 10, 5L, "Platinum II", 25L, 14L)), 0, 20, 1);
        when(playerService.getLeaderboard(1L, 0, 20)).thenReturn(page);

        mockMvc.perform(get("/api/v1/players/leaderboard").param("seasonId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].username").value("Notch"))
                .andExpect(jsonPath("$.content[0].wins").value(5))
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void getLeaderboard_invalidSize_returns400() throws Exception {
        mockMvc.perform(get("/api/v1/players/leaderboard").param("size", "200"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void stats_listTheNonRankedGameTypesAndNothingElse_REQ_011_03() throws Exception {
        UUID uuid = UUID.randomUUID();
        when(playerService.getPlayerStats(uuid)).thenReturn(new net.bowspleef.ranked.dto.PlayerStatsResponse(uuid, List.of(),
                List.of(new net.bowspleef.ranked.dto.PlayerGameTypeStatsResponse("bowspleef_classic", "Bow Spleef Classic", 6, 3, 2, 1, 6, 3, 2, 1))));

        mockMvc.perform(get("/api/v1/players/" + uuid + "/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3)) // uuid, ranked, gameTypes: no block that sums the types
                .andExpect(jsonPath("$.gameTypes[0].gameType").value("bowspleef_classic"))
                .andExpect(jsonPath("$.gameTypes[0].gameTypeDisplayName").value("Bow Spleef Classic"))
                .andExpect(jsonPath("$.gameTypes[0].matchesPlayed").value(6))
                .andExpect(jsonPath("$.gameTypes[0].wins").value(3))
                .andExpect(jsonPath("$.gameTypes[0].losses").value(2))
                .andExpect(jsonPath("$.gameTypes[0].draws").value(1))
                .andExpect(jsonPath("$.ranked").isArray());
    }

    @Test
    void search_givesThePlayersFound_REQ_059_11() throws Exception {
        UUID uuid = UUID.randomUUID();
        when(playerService.searchPlayers("tom", 25)).thenReturn(List.of(new PlayerSearchResponse(uuid, "Tomzy", "42")));

        mockMvc.perform(get("/api/v1/players/search").param("name", "tom"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].uuid").value(uuid.toString()))
                .andExpect(jsonPath("$[0].username").value("Tomzy"))
                .andExpect(jsonPath("$[0].discordId").value("42"));
    }

    @Test
    void search_refusesAnEmptyOrLongNameAndASizeAbove25_REQ_059_11() throws Exception {
        mockMvc.perform(get("/api/v1/players/search").param("name", ""))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/players/search").param("name", "a".repeat(17)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/players/search").param("name", "tom").param("size", "26"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void byName_foundOrNot_REQ_059_11() throws Exception {
        UUID uuid = UUID.randomUUID();
        when(playerService.getPlayerByName("tomzy")).thenReturn(new PlayerResponse(uuid, "Tomzy"));
        when(playerService.getPlayerByName("nobody")).thenThrow(PlayerNotFoundException.byName("nobody"));

        mockMvc.perform(get("/api/v1/players/by-name/tomzy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uuid").value(uuid.toString()));
        mockMvc.perform(get("/api/v1/players/by-name/nobody"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLAYER_NOT_FOUND"));
    }

    @Test
    void headToHead_givesThePageAndTheSummary_REQ_059_12() throws Exception {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        HeadToHeadResponse h2h = new HeadToHeadResponse(new PlayerSummaryResponse(a, "Alice"), new PlayerSummaryResponse(b, "Bob"),
                3L, "Season 3", new HeadToHeadSummaryResponse(1, 0, 0, 3, 1),
                List.of(new HeadToHeadMatchResponse(7L, OffsetDateTime.now(), 3, 1, 12, -12, true)), 0, 10, 1, 1);
        when(playerService.getHeadToHead(a, b, 3L, 0, 10)).thenReturn(h2h);

        mockMvc.perform(get("/api/v1/players/" + a + "/head-to-head/" + b).param("seasonId", "3").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.opponent.username").value("Bob"))
                .andExpect(jsonPath("$.seasonName").value("Season 3"))
                .andExpect(jsonPath("$.summary.gamesWon").value(3))
                .andExpect(jsonPath("$.content[0].opponentScore").value(1))
                .andExpect(jsonPath("$.content[0].opponentEloChange").value(-12))
                .andExpect(jsonPath("$.content[0].hasReplay").value(true))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void headToHead_unknownPlayerOrSeason_REQ_059_12() throws Exception {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        when(playerService.getHeadToHead(a, b, 1L, 0, 20)).thenThrow(new PlayerNotFoundException(b));
        when(playerService.getHeadToHead(a, b, 2L, 0, 20)).thenThrow(new RankedSeasonNotFoundException(2L));

        mockMvc.perform(get("/api/v1/players/" + a + "/head-to-head/" + b).param("seasonId", "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLAYER_NOT_FOUND"));
        mockMvc.perform(get("/api/v1/players/" + a + "/head-to-head/" + b).param("seasonId", "2"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/players/" + a + "/head-to-head/" + b))
                .andExpect(status().isBadRequest());
    }
}
