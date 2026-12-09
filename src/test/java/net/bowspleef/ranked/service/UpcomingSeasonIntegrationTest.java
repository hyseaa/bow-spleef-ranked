package net.bowspleef.ranked.service;

import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.client.MatchWebhookClient;
import net.bowspleef.ranked.dto.CashprizeDonationRequest;
import net.bowspleef.ranked.dto.CashprizeDonationResponse;
import net.bowspleef.ranked.dto.CashprizeSummaryResponse;
import net.bowspleef.ranked.dto.CreateMatchRequest;
import net.bowspleef.ranked.dto.RankedSeasonRequest;
import net.bowspleef.ranked.dto.RankedSeasonResponse;
import net.bowspleef.ranked.dto.TeamRequest;
import net.bowspleef.ranked.exception.ActiveSeasonAlreadyExistsException;
import net.bowspleef.ranked.exception.CashprizeClosedException;
import net.bowspleef.ranked.exception.CashprizeHasDonationsException;
import net.bowspleef.ranked.exception.NoActiveRankedSeasonException;
import net.bowspleef.ranked.exception.SeasonNotActiveException;
import net.bowspleef.ranked.exception.SeasonNotUpcomingException;
import net.bowspleef.ranked.exception.UpcomingSeasonAlreadyExistsException;
import net.bowspleef.ranked.mapper.GameTypeMapper;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.model.GameType;
import net.bowspleef.ranked.model.RankedSeason;
import net.bowspleef.ranked.model.RatingAlgorithm;
import net.bowspleef.ranked.model.SeasonStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec 069: upcoming seasons in PostgreSQL. */
class UpcomingSeasonIntegrationTest extends AbstractIntegrationTest {

    @MockBean
    private UsernameCache usernameCache;
    @MockBean
    private MatchWebhookClient matchWebhookClient;

    @Autowired
    private GameTypeMapper gameTypeMapper;
    @Autowired
    private RankedSeasonMapper rankedSeasonMapper;
    @Autowired
    private RankedSeasonService rankedSeasonService;
    @Autowired
    private CashprizeService cashprizeService;
    @Autowired
    private MatchService matchService;
    @Autowired
    private GameTypeService gameTypeService;
    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    static final String ADMIN = "111111111111111111";

    private String rankedGameType() {
        String name = "up_" + UUID.randomUUID().toString().substring(0, 8);
        GameType gameType = new GameType();
        gameType.setName(name);
        gameType.setDisplayName(name);
        gameType.setRanked(true);
        gameType.setTeamSize(1);
        gameTypeMapper.insert(gameType);
        return name;
    }

    private RankedSeason season(String gameType, boolean active, OffsetDateTime startsAt) {
        RankedSeason season = new RankedSeason();
        season.setName(gameType + (active ? " active" : " upcoming"));
        season.setGameType(gameType);
        season.setActive(active);
        season.setStartsAt(startsAt);
        season.setRatingAlgorithm(RatingAlgorithm.OPENSKILL_GAMES);
        return season;
    }

    @Test
    void anUpcomingSeasonIsStoredWithItsPlannedStartAndReadBack_REQ_069_04() {
        String gameType = rankedGameType();
        RankedSeason upcoming = season(gameType, false, null);
        OffsetDateTime planned = OffsetDateTime.parse("2027-01-15T18:00:00Z");
        upcoming.setPlannedStartsAt(planned);
        rankedSeasonMapper.insert(upcoming);

        RankedSeason read = rankedSeasonMapper.findUpcomingByGameType(gameType).orElseThrow();
        assertThat(read.getId()).isEqualTo(upcoming.getId());
        assertThat(read.getPlannedStartsAt()).isEqualTo(planned);
        assertThat(read.status()).isEqualTo(SeasonStatus.UPCOMING);
        assertThat(rankedSeasonMapper.findActiveByGameType(gameType)).isEmpty();
    }

    @Test
    void theStatusFollowsTheDates_REQ_069_04() {
        String gameType = rankedGameType();
        RankedSeason active = season(gameType, true, OffsetDateTime.now());
        rankedSeasonMapper.insert(active);
        assertThat(rankedSeasonMapper.findById(active.getId()).orElseThrow().status()).isEqualTo(SeasonStatus.ACTIVE);
        rankedSeasonMapper.deactivate(active.getId());
        assertThat(rankedSeasonMapper.findById(active.getId()).orElseThrow().status()).isEqualTo(SeasonStatus.ENDED);
    }

    @Test
    void aSecondUpcomingSeasonOfAGameTypeIsRefused_REQ_069_09() {
        String gameType = rankedGameType();
        rankedSeasonMapper.insert(season(gameType, false, null));
        assertThatThrownBy(() -> rankedSeasonMapper.insert(season(gameType, false, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
        // an upcoming season does not stop an active one of the same game type
        rankedSeasonMapper.insert(season(gameType, true, OffsetDateTime.now()));
        assertThat(rankedSeasonMapper.findActiveByGameType(gameType)).isPresent();
    }

    @Test
    void anActiveSeasonWithoutAStartDateIsRefused_REQ_069_04() {
        String gameType = rankedGameType();
        assertThatThrownBy(() -> rankedSeasonMapper.insert(season(gameType, true, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private RankedSeasonResponse createUpcoming(String gameType, OffsetDateTime planned) {
        return rankedSeasonService.createSeason(new RankedSeasonRequest(gameType + " next", gameType, true, planned));
    }

    @Test
    void anUpcomingSeasonIsCreatedBesideTheActiveOneAndTakesNoMatch_REQ_069_01_REQ_069_02() {
        String gameType = rankedGameType();
        RankedSeasonResponse upcoming = createUpcoming(gameType, null);
        assertThat(upcoming.status()).isEqualTo(SeasonStatus.UPCOMING);
        assertThat(upcoming.active()).isFalse();
        assertThat(upcoming.startsAt()).isNull();
        // the ranked mode stays closed with only an upcoming season
        assertThat(gameTypeService.getByName(gameType).active()).isFalse();
        assertThatThrownBy(() -> play(gameType)).isInstanceOf(NoActiveRankedSeasonException.class);
        // an active season can still be created beside it
        RankedSeasonResponse active = rankedSeasonService.createSeason(new RankedSeasonRequest(gameType + " now", gameType));
        assertThat(active.status()).isEqualTo(SeasonStatus.ACTIVE);
        assertThat(play(gameType).rankedSeasonId()).isEqualTo(active.id());
        assertThatThrownBy(() -> createUpcoming(gameType, null)).isInstanceOf(UpcomingSeasonAlreadyExistsException.class);
    }

    @Test
    void startMakesItActiveNowWhateverThePlannedDate_REQ_069_03_REQ_069_10() {
        String gameType = rankedGameType();
        OffsetDateTime planned = OffsetDateTime.now().plusDays(30);
        RankedSeasonResponse upcoming = createUpcoming(gameType, planned);
        assertThat(upcoming.plannedStartsAt()).isNotNull();

        RankedSeasonResponse started = rankedSeasonService.startSeason(upcoming.id());
        assertThat(started.status()).isEqualTo(SeasonStatus.ACTIVE);
        assertThat(started.startsAt()).isBefore(planned);
        assertThat(gameTypeService.getByName(gameType).active()).isTrue();
        assertThatThrownBy(() -> rankedSeasonService.startSeason(upcoming.id()))
                .isInstanceOf(SeasonNotUpcomingException.class);
    }

    @Test
    void startIsRefusedWhileTheGameTypeHasAnActiveSeason_REQ_069_03() {
        String gameType = rankedGameType();
        RankedSeasonResponse active = rankedSeasonService.createSeason(new RankedSeasonRequest(gameType + " now", gameType));
        RankedSeasonResponse upcoming = createUpcoming(gameType, null);
        assertThatThrownBy(() -> rankedSeasonService.startSeason(upcoming.id()))
                .isInstanceOf(ActiveSeasonAlreadyExistsException.class);
        assertThat(rankedSeasonService.getSeason(upcoming.id()).status()).isEqualTo(SeasonStatus.UPCOMING);
        // deactivating and starting stay two acts
        rankedSeasonService.deactivateSeason(active.id());
        assertThat(rankedSeasonService.startSeason(upcoming.id()).status()).isEqualTo(SeasonStatus.ACTIVE);
    }

    @Test
    void twoStartsAtOnceMakeOneActiveSeason_REQ_069_03() throws Exception {
        String a = rankedGameType();
        RankedSeasonResponse first = createUpcoming(a, null);
        // a second upcoming season of the same game type cannot exist; a race is between a start and a create
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Object> start = () -> rankedSeasonService.startSeason(first.id());
            Callable<Object> create = () -> rankedSeasonService.createSeason(new RankedSeasonRequest(a + " now", a));
            List<Future<Object>> results = pool.invokeAll(List.of(start, create));
            int ok = 0;
            for (Future<Object> result : results) {
                try {
                    result.get();
                    ok++;
                } catch (java.util.concurrent.ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOfAny(ActiveSeasonAlreadyExistsException.class,
                            org.springframework.dao.DuplicateKeyException.class);
                }
            }
            assertThat(ok).isBetween(1, 2);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ranked_season WHERE game_type = ? AND active",
                    Integer.class, a)).isEqualTo(1);
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void anUpcomingSeasonCannotBeDeactivated_REQ_069_03() {
        String gameType = rankedGameType();
        RankedSeasonResponse upcoming = createUpcoming(gameType, null);
        assertThatThrownBy(() -> rankedSeasonService.deactivateSeason(upcoming.id()))
                .isInstanceOf(SeasonNotActiveException.class);
        assertThat(rankedSeasonService.getSeason(upcoming.id()).status()).isEqualTo(SeasonStatus.UPCOMING);
    }

    @Test
    void anEligibleUpcomingSeasonTakesDonationsAndShowsEachPositionWithoutPlayers_REQ_069_06_REQ_069_07() {
        String gameType = rankedGameType();
        OffsetDateTime planned = OffsetDateTime.now().plusDays(7);
        RankedSeasonResponse upcoming = createUpcoming(gameType, planned);
        assertThat(cashprizeService.setEligible(upcoming.id(), true, ADMIN).open()).isTrue();
        cashprizeService.recordDonation(upcoming.id(), new CashprizeDonationRequest(null, "Bob", 10_000L, false, ADMIN));

        CashprizeSummaryResponse summary = cashprizeService.getSummary(upcoming.id());
        assertThat(summary.seasonStatus()).isEqualTo(SeasonStatus.UPCOMING);
        assertThat(summary.plannedStartsAt()).isNotNull();
        assertThat(summary.open()).isTrue();
        assertThat(summary.totalCents()).isEqualTo(10_000);
        assertThat(summary.fundingCents()).isEqualTo(1_000);
        assertThat(summary.prizesCents()).isEqualTo(9_000);
        assertThat(summary.positions().get(0).amountCents()).isEqualTo(4_500);
        assertThat(summary.positions()).allSatisfy(p -> assertThat(p.playerUuid()).isNull());
        assertThat(cashprizeService.getEligible()).anySatisfy(c -> {
            assertThat(c.seasonId()).isEqualTo(upcoming.id());
            assertThat(c.seasonStatus()).isEqualTo(SeasonStatus.UPCOMING);
        });

        // started, then ended: the donations stay, closed at the end
        rankedSeasonService.startSeason(upcoming.id());
        assertThat(cashprizeService.getCashprize(upcoming.id()).open()).isTrue();
        rankedSeasonService.deactivateSeason(upcoming.id());
        assertThatThrownBy(() -> cashprizeService.recordDonation(upcoming.id(),
                new CashprizeDonationRequest(null, "Bob", 100L, false, ADMIN)))
                .isInstanceOf(CashprizeClosedException.class);
        assertThat(cashprizeService.getCashprize(upcoming.id()).totalCents()).isEqualTo(10_000);
    }

    @Test
    void anUpcomingSeasonIsDeletedWithItsCashprizeOnlyWithoutADonation_REQ_069_11() {
        String gameType = rankedGameType();
        RankedSeasonResponse upcoming = createUpcoming(gameType, null);
        cashprizeService.setEligible(upcoming.id(), true, ADMIN);
        CashprizeDonationResponse donation = cashprizeService.recordDonation(upcoming.id(),
                new CashprizeDonationRequest(null, "Bob", 500L, false, ADMIN));

        assertThatThrownBy(() -> rankedSeasonService.deleteSeason(upcoming.id()))
                .isInstanceOf(CashprizeHasDonationsException.class);
        assertThat(rankedSeasonMapper.findById(upcoming.id())).isPresent();

        cashprizeService.deleteDonation(donation.id(), ADMIN);
        rankedSeasonService.deleteSeason(upcoming.id());
        assertThat(rankedSeasonMapper.findById(upcoming.id())).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cashprize_donation WHERE ranked_season_id = ?",
                Integer.class, upcoming.id())).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cashprize_donation_change WHERE donation_id = ?",
                Integer.class, donation.id())).isZero();
        // the game type can have a new upcoming season
        assertThat(createUpcoming(gameType, null).status()).isEqualTo(SeasonStatus.UPCOMING);
    }

    @Test
    void anActiveOrEndedSeasonCannotBeDeleted_REQ_069_11() {
        String gameType = rankedGameType();
        RankedSeasonResponse active = rankedSeasonService.createSeason(new RankedSeasonRequest(gameType + " now", gameType));
        assertThatThrownBy(() -> rankedSeasonService.deleteSeason(active.id()))
                .isInstanceOf(SeasonNotUpcomingException.class);
        rankedSeasonService.deactivateSeason(active.id());
        assertThatThrownBy(() -> rankedSeasonService.deleteSeason(active.id()))
                .isInstanceOf(SeasonNotUpcomingException.class);
    }

    private net.bowspleef.ranked.dto.MatchResponse play(String gameType) {
        return matchService.recordMatch(new CreateMatchRequest(gameType, "hysea-server",
                List.of(new TeamRequest(1, List.of(UUID.randomUUID())), new TeamRequest(0, List.of(UUID.randomUUID()))),
                null), null).match();
    }
}
