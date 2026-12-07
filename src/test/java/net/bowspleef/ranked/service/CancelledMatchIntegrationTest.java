package net.bowspleef.ranked.service;

import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.client.MatchWebhookClient;
import net.bowspleef.ranked.dto.CreateMatchRequest;
import net.bowspleef.ranked.dto.HeadToHeadResponse;
import net.bowspleef.ranked.dto.MatchResponse;
import net.bowspleef.ranked.dto.PlayerStatsResponse;
import net.bowspleef.ranked.dto.TeamRequest;
import net.bowspleef.ranked.exception.MatchAlreadyCancelledException;
import net.bowspleef.ranked.exception.MatchCancelWindowExpiredException;
import net.bowspleef.ranked.exception.MatchNotCancellableException;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Spec 068 (ADR-0052): a cancelled match stays in the database (unlike {@code DELETE /matches/{id}}) but is left
 * out of the stats, the list, head-to-head and the rating, exactly as a private match already is (ADR-0036), and
 * it still triggers a season recompute (ADR-0009).
 */
class CancelledMatchIntegrationTest extends AbstractIntegrationTest {

    private static final String SOURCE = "hysea-server";

    @MockBean
    private UsernameCache usernameCache;
    @MockBean
    private MatchWebhookClient matchWebhookClient;

    @Autowired
    private MatchService matchService;
    @Autowired
    private PlayerService playerService;
    @Autowired
    private EloRecomputeService eloRecomputeService;
    @Autowired
    private GameTypeMapper gameTypeMapper;
    @Autowired
    private RankedSeasonMapper rankedSeasonMapper;
    @Autowired
    private JdbcTemplate jdbc;

    private String rankedGameType() {
        String name = "cancel_" + UUID.randomUUID().toString().substring(0, 8);
        GameType gameType = new GameType();
        gameType.setName(name);
        gameType.setDisplayName(name);
        gameType.setRanked(true);
        gameType.setTeamSize(1);
        gameTypeMapper.insert(gameType);
        return name;
    }

    private String classicGameType() {
        String name = "cancel_classic_" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("INSERT INTO game_types (name, display_name, ranked) VALUES (?, ?, ?)", name, "Classic", false);
        return name;
    }

    private RankedSeason startSeason(String gameType) {
        RankedSeason season = new RankedSeason();
        season.setName(gameType);
        season.setStartsAt(OffsetDateTime.now());
        season.setGameType(gameType);
        season.setActive(true);
        season.setRatingAlgorithm(RatingAlgorithm.OPENSKILL);
        rankedSeasonMapper.insert(season);
        return season;
    }

    private MatchResponse play(String gameType, UUID winner, UUID loser) {
        return matchService.recordMatch(new CreateMatchRequest(gameType, SOURCE,
                List.of(new TeamRequest(1, List.of(winner)), new TeamRequest(0, List.of(loser))), null), null).match();
    }

    private List<Map<String, Object>> ratings(Long seasonId) {
        return jdbc.queryForList("SELECT player_uuid, elo FROM player_season_elo WHERE ranked_season_id = ? "
                + "ORDER BY player_uuid", seasonId);
    }

    @Test
    void cancelledMatchIsExcludedFromTheListButGettableById_REQ_068_05() {
        String gameType = rankedGameType();
        startSeason(gameType);
        MatchResponse kept = play(gameType, UUID.randomUUID(), UUID.randomUUID());
        MatchResponse cancelled = play(gameType, UUID.randomUUID(), UUID.randomUUID());

        matchService.cancelMatch(cancelled.id());

        assertThat(matchService.getMatchesByGameType(gameType, 0, 20).content())
                .extracting(MatchResponse::id).containsExactly(kept.id());
        MatchResponse reRead = matchService.getMatch(cancelled.id());
        assertThat(reRead.cancelledAt()).isNotNull();
    }

    @Test
    void cancelledMatchIsExcludedFromHeadToHeadAtOnceAndFromStatsAfterTheRecompute_REQ_068_05() {
        String gameType = rankedGameType();
        RankedSeason season = startSeason(gameType);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        play(gameType, alice, bob);
        MatchResponse toCancel = play(gameType, alice, bob);

        matchService.cancelMatch(toCancel.id());

        // head-to-head reads the match table directly: filtered at once, with no recompute needed
        HeadToHeadResponse h2h = playerService.getHeadToHead(alice, bob, season.getId(), 0, 20);
        assertThat(h2h.content()).hasSize(1);

        // player_season_elo.matches_played is corrected by the recompute the cancellation triggers (ADR-0009),
        // exactly as a hard delete already works: briefly stale until it runs.
        eloRecomputeService.recomputeSeasonElo(season.getId());
        PlayerStatsResponse stats = playerService.getPlayerStats(alice);
        assertThat(stats.ranked()).filteredOn(r -> r.getSeasonId().equals(season.getId())).singleElement()
                .satisfies(r -> assertThat(r.getMatchesPlayed()).isEqualTo(1));
    }

    @Test
    void cancellingARatedMatchMarksTheSeasonDirtyAndTheRecomputeDropsIt_REQ_068_04() {
        String gameType = rankedGameType();
        RankedSeason season = startSeason(gameType);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        play(gameType, alice, bob);
        MatchResponse toCancel = play(gameType, alice, bob);
        List<Map<String, Object>> ratingsWithBoth = ratings(season.getId());

        matchService.cancelMatch(toCancel.id());
        eloRecomputeService.recomputeSeasonElo(season.getId());

        assertThat(ratings(season.getId())).as("ratings after the recompute").isNotEqualTo(ratingsWithBoth);
    }

    @Test
    void cancelMatch_classicGameType_isRefused_REQ_068_01() {
        String gameType = classicGameType();
        MatchResponse match = play(gameType, UUID.randomUUID(), UUID.randomUUID());

        assertThatThrownBy(() -> matchService.cancelMatch(match.id())).isInstanceOf(MatchNotCancellableException.class);
    }

    @Test
    void cancelMatch_twice_isRefusedTheSecondTime_REQ_068_03() {
        String gameType = rankedGameType();
        startSeason(gameType);
        MatchResponse match = play(gameType, UUID.randomUUID(), UUID.randomUUID());

        matchService.cancelMatch(match.id());

        assertThatThrownBy(() -> matchService.cancelMatch(match.id())).isInstanceOf(MatchAlreadyCancelledException.class);
    }

    @Test
    void cancelMatch_olderThanOneHour_isRefused_REQ_068_03() {
        String gameType = rankedGameType();
        startSeason(gameType);
        MatchResponse match = play(gameType, UUID.randomUUID(), UUID.randomUUID());
        jdbc.update("UPDATE match SET played_at = played_at - INTERVAL '2 hours' WHERE id = ?", match.id());

        assertThatThrownBy(() -> matchService.cancelMatch(match.id())).isInstanceOf(MatchCancelWindowExpiredException.class);
    }

    @Test
    void getCancellableMatches_onlyRankedRecentAndNotCancelled_REQ_068_02_REQ_068_03() {
        String ranked = rankedGameType();
        startSeason(ranked);
        String classic = classicGameType();
        UUID player = UUID.randomUUID();
        UUID opponent = UUID.randomUUID();
        MatchResponse recentRanked = play(ranked, player, opponent);
        MatchResponse classicMatch = play(classic, player, opponent);
        MatchResponse oldRanked = play(ranked, player, opponent);
        jdbc.update("UPDATE match SET played_at = played_at - INTERVAL '2 hours' WHERE id = ?", oldRanked.id());
        MatchResponse alreadyCancelled = play(ranked, player, opponent);
        matchService.cancelMatch(alreadyCancelled.id());

        List<MatchResponse> cancellable = matchService.getCancellableMatches(player);

        assertThat(cancellable).extracting(MatchResponse::id).containsExactly(recentRanked.id());
    }
}
