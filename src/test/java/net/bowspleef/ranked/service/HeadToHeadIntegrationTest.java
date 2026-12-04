package net.bowspleef.ranked.service;

import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.dto.CreateMatchRequest;
import net.bowspleef.ranked.dto.HeadToHeadMatchResponse;
import net.bowspleef.ranked.dto.HeadToHeadResponse;
import net.bowspleef.ranked.dto.HeadToHeadSummaryResponse;
import net.bowspleef.ranked.dto.PlayerSearchResponse;
import net.bowspleef.ranked.dto.TeamRequest;
import net.bowspleef.ranked.exception.PlayerNotFoundException;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec 059 against a real database: players found by name, and the matches between two players. */
class HeadToHeadIntegrationTest extends AbstractIntegrationTest {

    /** It would call Mojang for every player. */
    @MockBean
    private UsernameCache usernameCache;

    @Autowired
    private MatchService matchService;
    @Autowired
    private PlayerService playerService;
    @Autowired
    private GameTypeMapper gameTypeMapper;
    @Autowired
    private RankedSeasonMapper rankedSeasonMapper;
    @Autowired
    private JdbcTemplate jdbc;

    // --- T1, T2: players by name ----------------------------------------------------------------------------------

    @Test
    void theSearchFindsANamePartIgnoringCase_thePrefixFirst_thenByName_REQ_059_11() {
        String tag = tag();
        UUID inside = player("x" + tag + "b");
        UUID prefixB = player(tag.toUpperCase() + "b");
        UUID prefixA = player(tag + "a");
        player(null);
        player("zz" + tag.substring(1) + "q");

        List<PlayerSearchResponse> found = playerService.searchPlayers(tag.toUpperCase(), 25);

        assertThat(found).extracting(PlayerSearchResponse::uuid).containsExactly(prefixA, prefixB, inside);
    }

    @Test
    void theSearchKeepsTheLimit_andGivesTheDiscordIdOfAVerifiedPlayer_REQ_059_11() {
        String tag = tag();
        UUID verified = player(tag + "a");
        jdbc.update("UPDATE player SET discord_id = ? WHERE uuid = ?", "d" + tag, verified);
        player(tag + "b");
        player(tag + "c");

        List<PlayerSearchResponse> found = playerService.searchPlayers(tag, 2);

        assertThat(found).hasSize(2);
        assertThat(found.get(0)).isEqualTo(new PlayerSearchResponse(verified, tag + "a", "d" + tag));
        assertThat(found.get(1).discordId()).isNull();
    }

    @Test
    void anUnderscoreIsNotAWildcard_REQ_059_11() {
        String tag = tag();
        UUID underscore = player(tag + "_x");
        player(tag + "ax");

        assertThat(playerService.searchPlayers(tag + "_", 25)).extracting(PlayerSearchResponse::uuid).containsExactly(underscore);
    }

    @Test
    void theExactNameIgnoresCase_andTheOneCachedLastWins_REQ_059_11() {
        String name = tag() + "Ex";
        UUID older = player(name);
        UUID newer = player(name.toLowerCase());
        jdbc.update("UPDATE player SET username_cached_at = NOW() - INTERVAL '1 day' WHERE uuid = ?", older);

        assertThat(playerService.getPlayerByName(name.toUpperCase()).uuid()).isEqualTo(newer);
        assertThatThrownBy(() -> playerService.getPlayerByName(tag() + "none")).isInstanceOf(PlayerNotFoundException.class);
    }

    // --- T3, T4: the head-to-head ---------------------------------------------------------------------------------

    @Test
    void theMatchesOfTheSeasonBetweenTheTwo_newestFirst_fromThePlayersSide_REQ_059_07_08_12() {
        String gameType = gameType(1);
        Long season = newSeason(gameType);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        Long first = match(gameType, 3, List.of(alice), 1, List.of(bob));
        Long second = match(gameType, 0, List.of(bob), 2, List.of(alice));
        match(gameType, 2, List.of(alice), 0, List.of(UUID.randomUUID()));
        Long third = match(gameType, 3, List.of(bob), 2, List.of(alice));
        jdbc.update("INSERT INTO match_replay (match_id, map, duration_ticks, format_version, size_bytes, sha256, data) "
                + "VALUES (?, 'dread', 100, 1, 1, ?, '\\x00')", second, "0".repeat(64));

        HeadToHeadResponse h2h = playerService.getHeadToHead(alice, bob, season, 0, 10);

        assertThat(h2h.total()).isEqualTo(3);
        assertThat(h2h.content()).extracting(HeadToHeadMatchResponse::matchId).containsExactly(third, second, first);
        HeadToHeadMatchResponse latest = h2h.content().get(0);
        assertThat(List.of(latest.score(), latest.opponentScore())).containsExactly(2, 3);
        assertThat(latest.eloChange()).isEqualTo(eloChange(third, alice));
        assertThat(latest.opponentEloChange()).isEqualTo(eloChange(third, bob));
        assertThat(latest.eloChange()).isNegative();
        assertThat(h2h.content()).extracting(HeadToHeadMatchResponse::hasReplay).containsExactly(false, true, false);
        assertThat(h2h.seasonId()).isEqualTo(season);
        assertThat(h2h.player().uuid()).isEqualTo(alice);
        assertThat(h2h.opponent().uuid()).isEqualTo(bob);

        HeadToHeadResponse fromBob = playerService.getHeadToHead(bob, alice, season, 0, 10);
        assertThat(List.of(fromBob.content().get(0).score(), fromBob.content().get(0).opponentScore())).containsExactly(3, 2);
    }

    @Test
    void theSummaryCountsMatchesAndGamesOverTheWholeSeason_onEveryPage_REQ_059_09() {
        String gameType = gameType(1);
        Long season = newSeason(gameType);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        match(gameType, 3, List.of(alice), 1, List.of(bob));
        match(gameType, 1, List.of(alice), 3, List.of(bob));
        match(gameType, 2, List.of(alice), 2, List.of(bob));
        match(gameType, 4, List.of(alice), 0, List.of(bob));

        HeadToHeadResponse page1 = playerService.getHeadToHead(alice, bob, season, 1, 2);

        assertThat(page1.content()).hasSize(2);
        assertThat(page1.totalPages()).isEqualTo(2);
        assertThat(page1.summary()).isEqualTo(new HeadToHeadSummaryResponse(2, 1, 1, 10, 6));
    }

    @Test
    void inTeamsOnlyTheMatchesAsOpponentsCount_REQ_059_07() {
        String gameType = gameType(2);
        Long season = newSeason(gameType);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        Long opponents = match(gameType, 3, List.of(alice, UUID.randomUUID()), 1, List.of(bob, UUID.randomUUID()));
        match(gameType, 3, List.of(alice, bob), 1, List.of(UUID.randomUUID(), UUID.randomUUID()));

        HeadToHeadResponse h2h = playerService.getHeadToHead(alice, bob, season, 0, 10);

        assertThat(h2h.content()).extracting(HeadToHeadMatchResponse::matchId).containsExactly(opponents);
        assertThat(h2h.summary()).isEqualTo(new HeadToHeadSummaryResponse(1, 0, 0, 3, 1));
    }

    @Test
    void anotherSeasonIsLeftOut_andNoMatchGivesAnEmptyPage_REQ_059_07_10() {
        String gameType = gameType(1);
        Long old = newSeason(gameType);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        match(gameType, 3, List.of(alice), 1, List.of(bob));
        jdbc.update("UPDATE ranked_season SET active = FALSE WHERE id = ?", old);
        Long current = newSeason(gameType);
        match(gameType, 3, List.of(alice), 1, List.of(UUID.randomUUID()));
        match(gameType, 3, List.of(bob), 1, List.of(UUID.randomUUID()));

        HeadToHeadResponse h2h = playerService.getHeadToHead(alice, bob, current, 0, 10);

        assertThat(h2h.total()).isZero();
        assertThat(h2h.content()).isEmpty();
        assertThat(h2h.summary()).isEqualTo(new HeadToHeadSummaryResponse(0, 0, 0, 0, 0));
        assertThat(playerService.getHeadToHead(alice, bob, old, 0, 10).total()).isEqualTo(1);
    }

    @Test
    void anUnknownPlayerOrSeasonIsRefused_REQ_059_12() {
        String gameType = gameType(1);
        Long season = newSeason(gameType);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        match(gameType, 3, List.of(alice), 1, List.of(bob));

        assertThatThrownBy(() -> playerService.getHeadToHead(alice, UUID.randomUUID(), season, 0, 10))
                .isInstanceOf(PlayerNotFoundException.class);
        assertThatThrownBy(() -> playerService.getHeadToHead(alice, bob, -1L, 0, 10))
                .isInstanceOf(RankedSeasonNotFoundException.class);
    }

    // --- helpers ------------------------------------------------------------------------------------------------

    /** A name part no other test uses: the database is shared by the integration tests. */
    private static String tag() {
        return "q" + UUID.randomUUID().toString().substring(0, 6);
    }

    private UUID player(String username) {
        UUID uuid = UUID.randomUUID();
        jdbc.update("INSERT INTO player (uuid, username, username_cached_at) VALUES (?, ?, NOW())", uuid, username);
        return uuid;
    }

    private Integer eloChange(Long matchId, UUID player) {
        return jdbc.queryForObject("SELECT elo_change FROM elo_history WHERE match_id = ? AND player_uuid = ?",
                Integer.class, matchId, player);
    }

    private Long match(String gameType, int scoreA, List<UUID> teamA, int scoreB, List<UUID> teamB) {
        return matchService.createMatch(new CreateMatchRequest(gameType, "discord_bot",
                Arrays.asList(new TeamRequest(scoreA, teamA), new TeamRequest(scoreB, teamB)), null)).id();
    }

    private String gameType(int teamSize) {
        String name = "h2h_" + UUID.randomUUID().toString().substring(0, 8);
        GameType gameType = new GameType();
        gameType.setName(name);
        gameType.setDisplayName(name);
        gameType.setRanked(true);
        gameType.setTeamSize(teamSize);
        gameTypeMapper.insert(gameType);
        return name;
    }

    private Long newSeason(String gameType) {
        RankedSeason season = new RankedSeason();
        season.setName(gameType + "_" + UUID.randomUUID().toString().substring(0, 4));
        season.setStartsAt(OffsetDateTime.now());
        season.setGameType(gameType);
        season.setActive(true);
        season.setRatingAlgorithm(RatingAlgorithm.OPENSKILL_GAMES);
        rankedSeasonMapper.insert(season);
        return season.getId();
    }
}
