package net.bowspleef.ranked.service;

import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.dto.CreateMatchRequest;
import net.bowspleef.ranked.dto.TeamRequest;
import net.bowspleef.ranked.mapper.GameTypeMapper;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.model.GameType;
import net.bowspleef.ranked.model.RankedSeason;
import net.bowspleef.ranked.model.RatingAlgorithm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec 054 against a real database: the lines of a season's export. */
class SeasonExportIntegrationTest extends AbstractIntegrationTest {

    /** Not under test, and it would call Mojang for every player. */
    @MockBean
    private UsernameCache usernameCache;

    @Autowired
    private MatchService matchService;
    @Autowired
    private SeasonExportService seasonExportService;
    @Autowired
    private GameTypeMapper gameTypeMapper;
    @Autowired
    private RankedSeasonMapper rankedSeasonMapper;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void onlyTheSeasonsMatchesOneLinePerPlayer_REQ_054_02() {
        String duels = gameType(true, 1);
        String teams = gameType(true, 2);
        String classic = gameType(false, 1);
        Long duelSeason = newSeason(duels);
        Long teamSeason = newSeason(teams);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        UUID d = UUID.randomUUID();

        createMatch(duels, null, new TeamRequest(1, List.of(a)), new TeamRequest(0, List.of(b)));
        createMatch(duels, null, new TeamRequest(0, List.of(a)), new TeamRequest(1, List.of(b)));
        createMatch(teams, null, new TeamRequest(2, List.of(a, b)), new TeamRequest(1, List.of(c, d)));
        createMatch(classic, null, new TeamRequest(1, List.of(a)), new TeamRequest(0, List.of(c)));

        assertThat(lines(duelSeason)).hasSize(1 + 4);
        assertThat(lines(teamSeason)).hasSize(1 + 4);
        assertThat(seasonExportService.export(duelSeason).matchCount()).isEqualTo(2);
        assertThat(seasonExportService.export(teamSeason).matchCount()).isEqualTo(1);
    }

    @Test
    void aLineCarriesTheMatchTheEloAndTheStats_REQ_054_03() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);
        UUID a = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
        UUID b = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

        Long id = createMatch(duels, Map.of(a, Map.of("playtime_milliseconds", 61000, "arrows_shot", 34,
                        "repulsors_used", 2, "tripleshot_used", 1, "double_jumps_used", 9)),
                new TeamRequest(3, List.of(a)), new TeamRequest(1, List.of(b)));
        jdbc.update("UPDATE player SET username = 'Ali, \"the\" ace' WHERE uuid = ?", a);
        jdbc.update("UPDATE match SET played_at = '2026-11-20T20:05:03Z' WHERE id = ?", id);
        Map<String, Object> eloA = jdbc.queryForMap(
                "SELECT elo_before, elo_after, elo_change FROM elo_history WHERE match_id = ? AND player_uuid = ?", id, a);

        List<String> lines = lines(season);

        assertThat(lines.get(1)).isEqualTo(id + ",2026-11-20T20:05:03Z,discord_bot,1," + a
                + ",\"Ali, \"\"the\"\" ace\",3,1,WON," + eloA.get("elo_before") + "," + eloA.get("elo_after") + ","
                + eloA.get("elo_change") + ",61000,34,2,1,9");
        assertThat(lines.get(2)).startsWith(id + ",2026-11-20T20:05:03Z,discord_bot,2," + b + ",,1,3,LOST,");
    }

    @Test
    void absentStatsAreEmptyFields_REQ_054_04() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);

        createMatch(duels, null, new TeamRequest(1, List.of(UUID.randomUUID())),
                new TeamRequest(0, List.of(UUID.randomUUID())));

        assertThat(lines(season).get(1)).endsWith(",,,,,");
    }

    @Test
    void linesFollowTheTimePlayed_REQ_054_06() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Long first = createMatch(duels, null, new TeamRequest(1, List.of(a)), new TeamRequest(0, List.of(b)));
        Long second = createMatch(duels, null, new TeamRequest(1, List.of(b)), new TeamRequest(0, List.of(a)));
        jdbc.update("UPDATE match SET played_at = NOW() + INTERVAL '1 hour' WHERE id = ?", first);

        List<String> lines = lines(season);

        assertThat(lines.get(1)).startsWith(second + ",");
        assertThat(lines.get(2)).startsWith(second + ",");
        assertThat(lines.get(3)).startsWith(first + ",");
    }

    @Test
    void aSeasonWithNoMatchIsTheHeader_REQ_054_07() {
        Long season = newSeason(gameType(true, 1));

        assertThat(lines(season)).containsExactly(String.join(",", SeasonMatchesCsv.HEADER));
    }

    @Test
    void anActiveThenAnEndedSeason_REQ_054_09() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);
        createMatch(duels, null, new TeamRequest(1, List.of(UUID.randomUUID())),
                new TeamRequest(0, List.of(UUID.randomUUID())));
        List<String> active = lines(season);

        rankedSeasonMapper.deactivate(season);

        assertThat(active).hasSize(3);
        assertThat(lines(season)).isEqualTo(active);
    }

    // --- helpers ------------------------------------------------------------------------------------------------

    private List<String> lines(Long seasonId) {
        String csv = new String(seasonExportService.export(seasonId).csv(), StandardCharsets.UTF_8);
        return Arrays.asList(csv.split("\r\n"));
    }

    private Long createMatch(String gameType, Map<UUID, Map<String, Object>> stats, TeamRequest... teams) {
        return matchService.createMatch(new CreateMatchRequest(gameType, "discord_bot", Arrays.asList(teams), stats))
                .id();
    }

    private String gameType(boolean ranked, int teamSize) {
        String name = "export_" + UUID.randomUUID().toString().substring(0, 8);
        GameType gameType = new GameType();
        gameType.setName(name);
        gameType.setDisplayName(name);
        gameType.setRanked(ranked);
        gameType.setTeamSize(teamSize);
        gameTypeMapper.insert(gameType);
        return name;
    }

    private Long newSeason(String gameType) {
        RankedSeason season = new RankedSeason();
        season.setName(gameType);
        season.setStartsAt(OffsetDateTime.now());
        season.setGameType(gameType);
        season.setActive(true);
        season.setRatingAlgorithm(RatingAlgorithm.OPENSKILL_GAMES);
        rankedSeasonMapper.insert(season);
        return season.getId();
    }
}
