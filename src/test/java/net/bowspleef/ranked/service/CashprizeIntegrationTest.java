package net.bowspleef.ranked.service;

import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.client.MatchWebhookClient;
import net.bowspleef.ranked.dto.CashprizeDonationCorrection;
import net.bowspleef.ranked.dto.CashprizeDonationRequest;
import net.bowspleef.ranked.dto.CashprizeDonationResponse;
import net.bowspleef.ranked.dto.CashprizePositionResponse;
import net.bowspleef.ranked.dto.CashprizeResponse;
import net.bowspleef.ranked.dto.CashprizeSummaryResponse;
import net.bowspleef.ranked.dto.CreateMatchRequest;
import net.bowspleef.ranked.dto.MatchResponse;
import net.bowspleef.ranked.dto.TeamRequest;
import net.bowspleef.ranked.exception.PrizeNotFoundException;
import net.bowspleef.ranked.dto.PageResponse;
import net.bowspleef.ranked.exception.CashprizeClosedException;
import net.bowspleef.ranked.exception.DonationNotFoundException;
import net.bowspleef.ranked.exception.CashprizeHasDonationsException;
import net.bowspleef.ranked.exception.CashprizeNotFoundException;
import net.bowspleef.ranked.mapper.CashprizeDonationMapper;
import net.bowspleef.ranked.mapper.CashprizeMapper;
import net.bowspleef.ranked.mapper.CashprizePrizeMapper;
import net.bowspleef.ranked.mapper.GameTypeMapper;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.model.Cashprize;
import net.bowspleef.ranked.model.CashprizeDonation;
import net.bowspleef.ranked.model.CashprizePrize;
import net.bowspleef.ranked.model.GameType;
import net.bowspleef.ranked.model.RankedSeason;
import net.bowspleef.ranked.model.RatingAlgorithm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec 048 (ADR-0055): the cashprize ledger in PostgreSQL. */
class CashprizeIntegrationTest extends AbstractIntegrationTest {

    static final String ADMIN = "111111111111111111";

    @MockBean
    private UsernameCache usernameCache;
    @MockBean
    private MatchWebhookClient matchWebhookClient;

    @Autowired
    private CashprizeService cashprizeService;
    @Autowired
    private RankedSeasonService rankedSeasonService;
    @Autowired
    private MatchService matchService;
    @Autowired
    private CashprizeMapper cashprizeMapper;
    @Autowired
    private CashprizeDonationMapper donationMapper;
    @Autowired
    private CashprizePrizeMapper prizeMapper;
    @Autowired
    private GameTypeMapper gameTypeMapper;
    @Autowired
    private RankedSeasonMapper rankedSeasonMapper;
    @Autowired
    private JdbcTemplate jdbc;

    private RankedSeason startSeason() {
        String name = "cash_" + UUID.randomUUID().toString().substring(0, 8);
        GameType gameType = new GameType();
        gameType.setName(name);
        gameType.setDisplayName(name);
        gameType.setRanked(true);
        gameType.setTeamSize(1);
        gameTypeMapper.insert(gameType);
        RankedSeason season = new RankedSeason();
        season.setName(name);
        season.setStartsAt(OffsetDateTime.now());
        season.setGameType(name);
        season.setActive(true);
        season.setRatingAlgorithm(RatingAlgorithm.OPENSKILL_GAMES);
        rankedSeasonMapper.insert(season);
        return season;
    }

    private Cashprize insertCashprize(Long seasonId) {
        Cashprize c = new Cashprize();
        c.setRankedSeasonId(seasonId);
        c.setEligible(true);
        c.setFundingShareBp(CashprizeMath.DEFAULT_FUNDING_SHARE_BP);
        c.setUpdatedByDiscordId(ADMIN);
        cashprizeMapper.insert(c);
        return c;
    }

    private CashprizeDonation donation(Long seasonId, long cents) {
        CashprizeDonation d = new CashprizeDonation();
        d.setRankedSeasonId(seasonId);
        d.setDonorName("Donor");
        d.setAmountCents(cents);
        d.setRecordedByDiscordId(ADMIN);
        return d;
    }

    @Test
    void ledgerRowsReadBack_REQ_048_04_REQ_048_12() {
        Long seasonId = startSeason().getId();
        insertCashprize(seasonId);
        cashprizeMapper.insertSplitShare(seasonId, 1, 6000);
        cashprizeMapper.insertSplitShare(seasonId, 2, 4000);

        CashprizeDonation first = donation(seasonId, 1250);
        donationMapper.insert(first);
        CashprizeDonation second = donation(seasonId, 500);
        donationMapper.insert(second);

        assertThat(first.getId()).isNotNull();
        assertThat(first.getRecordedAt()).isNotNull();
        assertThat(cashprizeMapper.findBySeasonId(seasonId)).get()
                .satisfies(c -> assertThat(c.getFundingShareBp()).isEqualTo(1000));
        assertThat(cashprizeMapper.findSplit(seasonId)).containsExactly(6000, 4000);
        assertThat(donationMapper.totalBySeason(seasonId)).isEqualTo(1750);

        donationMapper.softDelete(second.getId());
        assertThat(donationMapper.totalBySeason(seasonId)).isEqualTo(1250);
        assertThat(donationMapper.findActiveById(second.getId())).isEmpty();
        // the row stays, so the total can be rebuilt (REQ-048-12)
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cashprize_donation WHERE ranked_season_id = ?",
                Long.class, seasonId)).isEqualTo(2);
    }

    @Test
    void checksRefuseZeroCentsAndAShareAbove100Percent_REQ_048_04_REQ_048_08() {
        Long seasonId = startSeason().getId();
        insertCashprize(seasonId);

        assertThatThrownBy(() -> donationMapper.insert(donation(seasonId, 0)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> cashprizeMapper.updateFundingShare(seasonId, 10_001, ADMIN))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void donationLinkAndPrizes_REQ_048_03_REQ_048_13() {
        cashprizeMapper.updateDonationLink("https://paypal.me/example", ADMIN);
        assertThat(cashprizeMapper.findDonationLink()).isEqualTo("https://paypal.me/example");

        Long seasonId = startSeason().getId();
        insertCashprize(seasonId);
        UUID player = UUID.randomUUID();
        jdbc.update("INSERT INTO player (uuid) VALUES (?)", player);
        CashprizePrize prize = new CashprizePrize();
        prize.setRankedSeasonId(seasonId);
        prize.setPosition(1);
        prize.setPlayerUuid(player);
        prize.setShareBp(5000);
        prize.setAmountCents(4500);
        prizeMapper.insert(prize);

        assertThat(prizeMapper.markPaid(seasonId, 1, ADMIN)).isEqualTo(1);
        assertThat(prizeMapper.markPaid(seasonId, 2, ADMIN)).isZero();
        assertThat(prizeMapper.findBySeason(seasonId)).singleElement().satisfies(p -> {
            assertThat(p.getPlayerUuid()).isEqualTo(player);
            assertThat(p.getPaidAt()).isNotNull();
            assertThat(p.getPaidByDiscordId()).isEqualTo(ADMIN);
        });
    }

    @Test
    void markedEligibleWithTheDefaultsAndKeptUntilUnmarked_REQ_048_01_REQ_048_09_REQ_048_19() {
        Long seasonId = startSeason().getId();

        CashprizeResponse created = cashprizeService.setEligible(seasonId, true, ADMIN);

        assertThat(created.eligible()).isTrue();
        assertThat(created.open()).isTrue();
        assertThat(created.fundingShareBp()).isEqualTo(1000);
        assertThat(created.splitBp()).containsExactly(5000, 2500, 1000, 500, 300, 200, 200, 100, 100, 100);
        assertThat(cashprizeService.getEligible()).extracting(CashprizeResponse::seasonId).contains(seasonId);

        donationMapper.insert(donation(seasonId, 300));
        cashprizeService.setEligible(seasonId, false, ADMIN);
        assertThat(cashprizeService.getEligible()).extracting(CashprizeResponse::seasonId).doesNotContain(seasonId);
        assertThatThrownBy(() -> cashprizeService.getCashprize(seasonId)).isInstanceOf(CashprizeNotFoundException.class);

        // eligible again: the donations were kept
        assertThat(cashprizeService.setEligible(seasonId, true, ADMIN).totalCents()).isEqualTo(300);
    }

    @Test
    void splitAndFundingShareSetOnlyBeforeTheFirstDonation_REQ_048_16() {
        Long seasonId = startSeason().getId();
        cashprizeService.setEligible(seasonId, true, ADMIN);

        cashprizeService.setFundingShare(seasonId, 1500, ADMIN);
        CashprizeResponse split = cashprizeService.setSplit(seasonId, List.of(7000, 3000), ADMIN);
        assertThat(split.fundingShareBp()).isEqualTo(1500);
        assertThat(split.splitBp()).containsExactly(7000, 3000);

        donationMapper.insert(donation(seasonId, 100));
        assertThatThrownBy(() -> cashprizeService.setSplit(seasonId, List.of(10_000), ADMIN))
                .isInstanceOf(CashprizeHasDonationsException.class);
        assertThatThrownBy(() -> cashprizeService.setFundingShare(seasonId, 0, ADMIN))
                .isInstanceOf(CashprizeHasDonationsException.class);
    }

    private CashprizeDonationResponse give(Long seasonId, String member, String name, long cents, boolean anonymous) {
        return cashprizeService.recordDonation(seasonId,
                new CashprizeDonationRequest(member, name, cents, anonymous, ADMIN));
    }

    @Test
    void recordedDonationsMakeTheTotalAndAreListedNewestFirst_REQ_048_04_REQ_048_07_REQ_048_14() {
        Long seasonId = startSeason().getId();
        cashprizeService.setEligible(seasonId, true, ADMIN);

        CashprizeDonationResponse member = give(seasonId, "222", "Alice", 1250, false);
        CashprizeDonationResponse typed = give(seasonId, null, "  Bob  ", 500, false);
        CashprizeDonationResponse anonymous = give(seasonId, "333", "Carol", 2000, true);

        assertThat(member.donorDiscordId()).isEqualTo("222");
        assertThat(typed.donorDiscordId()).isNull();
        assertThat(typed.donorName()).isEqualTo("Bob");
        assertThat(anonymous.anonymous()).isTrue();
        assertThat(anonymous.donorName()).isEqualTo("Carol");
        assertThat(cashprizeService.getCashprize(seasonId).totalCents()).isEqualTo(3750);

        PageResponse<CashprizeDonationResponse> first = cashprizeService.getDonations(seasonId, 0, 2);
        assertThat(first.total()).isEqualTo(3);
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(first.content()).extracting(CashprizeDonationResponse::id)
                .containsExactly(anonymous.id(), typed.id());
        assertThat(cashprizeService.getDonations(seasonId, 1, 2).content()).extracting(CashprizeDonationResponse::id)
                .containsExactly(member.id());
    }

    @Test
    void correctionsAndDeletionsAreKeptInTheHistory_REQ_048_12_REQ_048_17() {
        Long seasonId = startSeason().getId();
        cashprizeService.setEligible(seasonId, true, ADMIN);
        CashprizeDonationResponse d = give(seasonId, "222", "Alice", 1000, false);

        CashprizeDonationResponse corrected = cashprizeService.correctDonation(d.id(),
                new CashprizeDonationCorrection(null, "Alice B", 1500L, true, ADMIN));
        assertThat(corrected.amountCents()).isEqualTo(1500);
        assertThat(corrected.donorName()).isEqualTo("Alice B");
        assertThat(corrected.donorDiscordId()).isNull();
        assertThat(corrected.anonymous()).isTrue();
        assertThat(cashprizeService.getCashprize(seasonId).totalCents()).isEqualTo(1500);

        cashprizeService.deleteDonation(d.id(), ADMIN);
        assertThat(cashprizeService.getCashprize(seasonId).totalCents()).isZero();
        assertThat(cashprizeService.getDonations(seasonId, 0, 10).content()).isEmpty();
        assertThatThrownBy(() -> cashprizeService.deleteDonation(d.id(), ADMIN))
                .isInstanceOf(DonationNotFoundException.class);

        assertThat(donationMapper.findChanges(d.id())).satisfiesExactly(
                c -> {
                    assertThat(c.getAction()).isEqualTo("CORRECTED");
                    assertThat(c.getBeforeJson()).contains("\"amountCents\": 1000").contains("\"donorDiscordId\": \"222\"");
                    assertThat(c.getAfterJson()).contains("\"amountCents\": 1500");
                    assertThat(c.getChangedByDiscordId()).isEqualTo(ADMIN);
                },
                c -> {
                    assertThat(c.getAction()).isEqualTo("DELETED");
                    assertThat(c.getBeforeJson()).contains("\"amountCents\": 1500");
                    assertThat(c.getAfterJson()).isNull();
                });
    }

    @Test
    void noDonationForAnIneligibleOrEndedSeason_REQ_048_17_REQ_048_18() {
        Long ineligible = startSeason().getId();
        assertThatThrownBy(() -> give(ineligible, null, "Bob", 100, false))
                .isInstanceOf(CashprizeNotFoundException.class);

        RankedSeason season = startSeason();
        cashprizeService.setEligible(season.getId(), true, ADMIN);
        CashprizeDonationResponse d = give(season.getId(), null, "Bob", 100, false);
        rankedSeasonMapper.deactivate(season.getId());

        assertThatThrownBy(() -> give(season.getId(), null, "Bob", 100, false))
                .isInstanceOf(CashprizeClosedException.class);
        assertThatThrownBy(() -> cashprizeService.correctDonation(d.id(),
                new CashprizeDonationCorrection(null, null, 200L, null, ADMIN)))
                .isInstanceOf(CashprizeClosedException.class);
        assertThatThrownBy(() -> cashprizeService.deleteDonation(d.id(), ADMIN))
                .isInstanceOf(CashprizeClosedException.class);
        assertThat(cashprizeService.getCashprize(season.getId()).totalCents()).isEqualTo(100);
    }

    /** Records a 1-0 match: the winner gains Elo, so a chain of wins orders the leaderboard. */
    private MatchResponse play(String gameType, UUID winner, UUID loser) {
        return matchService.recordMatch(new CreateMatchRequest(gameType, "hysea-server",
                List.of(new TeamRequest(1, List.of(winner)), new TeamRequest(0, List.of(loser))), null), null).match();
    }

    /** The UUIDs of the season's Elo leaderboard, best first, as {@code /hy-leaderboard} orders them. */
    private List<UUID> leaderboard(Long seasonId) {
        return jdbc.queryForList("SELECT player_uuid FROM player_season_elo WHERE ranked_season_id = ? "
                + "ORDER BY elo DESC, player_uuid ASC", UUID.class, seasonId);
    }

    @Test
    void deactivationFreezesTheTop10WithTheirAmounts_REQ_048_10_REQ_048_06() {
        RankedSeason season = startSeason();
        Long seasonId = season.getId();
        cashprizeService.setEligible(seasonId, true, ADMIN);
        for (int i = 0; i < 6; i++) {
            play(season.getGameType(), UUID.randomUUID(), UUID.randomUUID());
        }
        give(seasonId, null, "Bob", 10_000, false);

        CashprizeSummaryResponse running = cashprizeService.getSummary(seasonId);
        assertThat(running.open()).isTrue();
        assertThat(running.frozenAt()).isNull();
        List<UUID> before = leaderboard(seasonId);
        assertThat(running.positions()).extracting(CashprizePositionResponse::playerUuid)
                .containsExactlyElementsOf(before.subList(0, 10));

        rankedSeasonService.deactivateSeason(seasonId);

        CashprizeSummaryResponse ended = cashprizeService.getSummary(seasonId);
        assertThat(ended.open()).isFalse();
        assertThat(ended.frozenAt()).isNotNull();
        assertThat(ended.totalCents()).isEqualTo(10_000);
        assertThat(ended.fundingCents()).isEqualTo(1_000);
        assertThat(ended.poolCents()).isEqualTo(9_000);
        assertThat(ended.positions()).extracting(CashprizePositionResponse::amountCents)
                .containsExactly(4500L, 2250L, 900L, 450L, 270L, 180L, 180L, 90L, 90L, 90L);
        assertThat(ended.positions()).extracting(CashprizePositionResponse::playerUuid)
                .containsExactlyElementsOf(before.subList(0, 10));
        assertThat(ended.prizesCents()).isEqualTo(9_000);
        assertThatThrownBy(() -> give(seasonId, null, "Late", 100, false)).isInstanceOf(CashprizeClosedException.class);
    }

    @Test
    void fewerPlayersThanPositionsLeavesTheRestToTheFunding_REQ_048_10_REQ_048_19() {
        RankedSeason season = startSeason();
        Long seasonId = season.getId();
        cashprizeService.setEligible(seasonId, true, ADMIN);
        play(season.getGameType(), UUID.randomUUID(), UUID.randomUUID());
        give(seasonId, null, "Bob", 10_000, false);

        rankedSeasonService.deactivateSeason(seasonId);

        CashprizeSummaryResponse ended = cashprizeService.getSummary(seasonId);
        assertThat(ended.positions()).hasSize(10);
        assertThat(ended.positions().subList(2, 10)).allMatch(p -> p.playerUuid() == null);
        assertThat(ended.prizesCents()).isEqualTo(4500 + 2250);
        assertThat(ended.fundingCents()).isEqualTo(10_000 - 4500 - 2250);
        assertThat(prizeMapper.findBySeason(seasonId)).hasSize(2);
    }

    @Test
    void aStaleSeasonIsRecomputedBeforeTheFreeze_REQ_048_10() {
        RankedSeason season = startSeason();
        Long seasonId = season.getId();
        cashprizeService.setEligible(seasonId, true, ADMIN);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        play(season.getGameType(), alice, bob);
        MatchResponse toCancel = play(season.getGameType(), alice, bob);
        play(season.getGameType(), bob, alice);
        play(season.getGameType(), bob, alice);
        // Alice won 2, Bob won 2; cancelling one of Alice's wins leaves Bob first once recomputed.
        matchService.cancelMatch(toCancel.id());
        assertThat(rankedSeasonMapper.findById(seasonId)).get().satisfies(s -> assertThat(s.isEloDirty()).isTrue());

        rankedSeasonService.deactivateSeason(seasonId);

        assertThat(rankedSeasonMapper.findById(seasonId)).get().satisfies(s -> assertThat(s.isEloDirty()).isFalse());
        assertThat(prizeMapper.findBySeason(seasonId)).extracting(CashprizePrize::getPlayerUuid)
                .containsExactlyElementsOf(leaderboard(seasonId));
        assertThat(prizeMapper.findBySeason(seasonId).get(0).getPlayerUuid()).isEqualTo(bob);
    }

    @Test
    void theFrozenPrizesDoNotMoveAfterwards_REQ_048_10() {
        RankedSeason season = startSeason();
        Long seasonId = season.getId();
        cashprizeService.setEligible(seasonId, true, ADMIN);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        MatchResponse match = play(season.getGameType(), alice, bob);
        rankedSeasonService.deactivateSeason(seasonId);

        matchService.cancelMatch(match.id());
        cashprizeService.freezeIfEligible(seasonId);

        assertThat(prizeMapper.findBySeason(seasonId)).extracting(CashprizePrize::getPlayerUuid)
                .containsExactly(alice, bob);
    }

    @Test
    void anIneligibleSeasonIsNotFrozen_REQ_048_10() {
        RankedSeason season = startSeason();
        cashprizeService.setEligible(season.getId(), true, ADMIN);
        cashprizeService.setEligible(season.getId(), false, ADMIN);

        rankedSeasonService.deactivateSeason(season.getId());

        assertThat(cashprizeMapper.findBySeasonId(season.getId())).get()
                .satisfies(c -> assertThat(c.getFrozenAt()).isNull());
    }

    @Test
    void aFrozenPrizeIsMarkedPaidOnce_REQ_048_13() {
        RankedSeason season = startSeason();
        Long seasonId = season.getId();
        cashprizeService.setEligible(seasonId, true, ADMIN);
        UUID alice = UUID.randomUUID();
        play(season.getGameType(), alice, UUID.randomUUID());
        give(seasonId, "222", "Alice", 2_000, false);
        assertThatThrownBy(() -> cashprizeService.markPaid(seasonId, 1, ADMIN))
                .isInstanceOf(PrizeNotFoundException.class);

        rankedSeasonService.deactivateSeason(seasonId);
        CashprizePositionResponse paid = cashprizeService.markPaid(seasonId, 1, ADMIN);

        assertThat(paid.playerUuid()).isEqualTo(alice);
        assertThat(paid.amountCents()).isEqualTo(900);
        assertThat(paid.paidAt()).isNotNull();
        assertThat(cashprizeService.markPaid(seasonId, 1, ADMIN).paidAt()).isEqualTo(paid.paidAt());
        assertThat(cashprizeService.getSummary(seasonId).positions().get(0).paidAt()).isEqualTo(paid.paidAt());
        assertThatThrownBy(() -> cashprizeService.markPaid(seasonId, 5, ADMIN))
                .isInstanceOf(PrizeNotFoundException.class);
    }
}
