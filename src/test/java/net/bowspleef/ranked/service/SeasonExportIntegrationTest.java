package net.bowspleef.ranked.service;

import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.dto.CreateMatchRequest;
import net.bowspleef.ranked.dto.SeasonExportResponse;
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

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec 054 against a real database: what a season's export holds. */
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
    void onlyTheSeasonsMatches_REQ_054_02() {
        String duels = gameType(true, 1);
        String teams = gameType(true, 2);
        String classic = gameType(false, 1);
        Long duelSeason = newSeason(duels);
        Long teamSeason = newSeason(teams);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        UUID d = UUID.randomUUID();

        Long d1 = createMatch(duels, null, new TeamRequest(1, List.of(a)), new TeamRequest(0, List.of(b)));
        Long d2 = createMatch(duels, null, new TeamRequest(0, List.of(a)), new TeamRequest(1, List.of(b)));
        Long t1 = createMatch(teams, null, new TeamRequest(2, List.of(a, b)), new TeamRequest(1, List.of(c, d)));
        createMatch(classic, null, new TeamRequest(1, List.of(a)), new TeamRequest(0, List.of(c)));

        assertThat(export(duelSeason).matches()).extracting(SeasonExportResponse.Match::id).containsExactly(d1, d2);
        List<SeasonExportResponse.Match> teamMatches = export(teamSeason).matches();
        assertThat(teamMatches).extracting(SeasonExportResponse.Match::id).containsExactly(t1);
        assertThat(teamMatches.get(0).teams().get(0).players()).extracting(SeasonExportResponse.Player::uuid)
                .containsExactlyElementsOf(sorted(a, b));
        assertThat(teamMatches.get(0).teams().get(1).players()).extracting(SeasonExportResponse.Player::uuid)
                .containsExactlyElementsOf(sorted(c, d));
    }

    @Test
    void aMatchCarriesItsTeamsTheEloAndTheStats_REQ_054_03() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();

        Long id = createMatch(duels, Map.of(a, Map.of("arrows_shot", 34, "double_jumps_used", 9)),
                new TeamRequest(1, List.of(b)), new TeamRequest(3, List.of(a)));
        jdbc.update("UPDATE player SET username = 'Alice' WHERE uuid = ?", a);
        Map<String, Object> eloA = jdbc.queryForMap(
                "SELECT elo_before, elo_after, elo_change FROM elo_history WHERE match_id = ? AND player_uuid = ?", id, a);

        SeasonExportResponse.Match match = export(season).matches().get(0);

        assertThat(match.id()).isEqualTo(id);
        assertThat(match.playedAt()).isNotNull();
        assertThat(match.teams()).extracting(SeasonExportResponse.Team::score).containsExactly(1, 3);
        SeasonExportResponse.Player alice = match.teams().get(1).players().get(0);
        assertThat(alice.uuid()).isEqualTo(a);
        assertThat(alice.name()).isEqualTo("Alice");
        assertThat(alice.info()).isEqualTo(new SeasonExportResponse.Info((Integer) eloA.get("elo_before"),
                (Integer) eloA.get("elo_after"), (Integer) eloA.get("elo_change"),
                Map.of("arrows_shot", 34, "double_jumps_used", 9)));
    }

    @Test
    void absentValuesAreNull_REQ_054_04() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);
        UUID b = UUID.randomUUID();

        createMatch(duels, null, new TeamRequest(1, List.of(UUID.randomUUID())), new TeamRequest(0, List.of(b)));

        SeasonExportResponse.Player player = export(season).matches().get(0).teams().get(1).players().get(0);
        assertThat(player.uuid()).isEqualTo(b);
        assertThat(player.name()).isNull();
        assertThat(player.info().stats()).isNull();
    }

    @Test
    void matchesFollowTheTimePlayed_REQ_054_06() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Long first = createMatch(duels, null, new TeamRequest(1, List.of(a)), new TeamRequest(0, List.of(b)));
        Long second = createMatch(duels, null, new TeamRequest(1, List.of(b)), new TeamRequest(0, List.of(a)));
        jdbc.update("UPDATE match SET played_at = NOW() + INTERVAL '1 hour' WHERE id = ?", first);

        assertThat(export(season).matches()).extracting(SeasonExportResponse.Match::id).containsExactly(second, first);
    }

    @Test
    void anEmptySeasonStillGivesItsFormatAndEverySchema_REQ_067_08_REQ_067_09() {
        SeasonExportResponse body = export(newSeason(gameType(true, 1)));

        assertThat(body.formatVersion()).isEqualTo(1);
        assertThat(body.statsSchemas()).containsExactly(
                Map.entry("1", "http://localhost/schemas/match-stats/1.json"),
                Map.entry("2", "http://localhost/schemas/match-stats/2.json"),
                Map.entry("3", "http://localhost/schemas/match-stats/3.json"));
    }

    @Test
    void theStatsSentWithTheirVersionAreExportedAsSent_REQ_067_10() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);
        UUID a = UUID.randomUUID();
        Map<String, Object> stats = Map.of("stats_version", 3, "playtime_milliseconds", 1000, "arrows", List.of(List.of(100, 1.0)));

        createMatch(duels, Map.of(a, stats), new TeamRequest(1, List.of(a)), new TeamRequest(0, List.of(UUID.randomUUID())));

        assertThat(export(season).matches().get(0).teams().get(0).players().get(0).info().stats()).isEqualTo(stats);
    }

    @Test
    void aSeasonWithNoMatchIsEmpty_REQ_054_07() {
        SeasonExportResponse body = export(newSeason(gameType(true, 1)));

        assertThat(body.matches()).isEmpty();
        assertThat(body.elos()).isEmpty();
    }

    @Test
    void anActiveThenAnEndedSeason_REQ_054_09() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);
        createMatch(duels, null, new TeamRequest(1, List.of(UUID.randomUUID())),
                new TeamRequest(0, List.of(UUID.randomUUID())));
        SeasonExportResponse active = export(season);

        rankedSeasonMapper.deactivate(season);

        assertThat(active.matches()).hasSize(1);
        assertThat(export(season)).isEqualTo(active);
    }

    @Test
    void theElosOfEveryPlayerRated_highestFirst_REQ_054_13() {
        String duels = gameType(true, 1);
        Long season = newSeason(duels);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        createMatch(duels, null, new TeamRequest(1, List.of(a)), new TeamRequest(0, List.of(b)));
        createMatch(duels, null, new TeamRequest(1, List.of(a)), new TeamRequest(0, List.of(c)));

        List<SeasonExportResponse.Elo> elos = export(season).elos();

        List<Map<String, Object>> expected = jdbc.queryForList("SELECT player_uuid, elo FROM player_season_elo "
                + "WHERE ranked_season_id = ? ORDER BY elo DESC, player_uuid", season);
        assertThat(elos).hasSize(3);
        assertThat(elos.get(0).uuid()).isEqualTo(a);
        assertThat(elos).extracting(SeasonExportResponse.Elo::uuid)
                .containsExactlyElementsOf(expected.stream().map(r -> (UUID) r.get("player_uuid")).toList());
        assertThat(elos).extracting(SeasonExportResponse.Elo::elo)
                .containsExactlyElementsOf(expected.stream().map(r -> (Integer) r.get("elo")).toList());
    }

    // --- helpers ------------------------------------------------------------------------------------------------

    private SeasonExportResponse export(Long seasonId) {
        return seasonExportService.export(seasonId).body();
    }

    private static List<UUID> sorted(UUID... uuids) {
        // PostgreSQL orders UUIDs by their bytes, i.e. their text; Java's compareTo is signed
        return Arrays.stream(uuids).sorted(java.util.Comparator.comparing(UUID::toString)).toList();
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
