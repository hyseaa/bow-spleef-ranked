package net.bowspleef.ranked.service;

import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.client.MatchWebhookClient;
import net.bowspleef.ranked.dto.CashprizeDonationCorrection;
import net.bowspleef.ranked.dto.CashprizeDonationRequest;
import net.bowspleef.ranked.dto.CashprizeDonationResponse;
import net.bowspleef.ranked.dto.CashprizeResponse;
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
        c.setHostingShareBp(CashprizeMath.DEFAULT_HOSTING_SHARE_BP);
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
                .satisfies(c -> assertThat(c.getHostingShareBp()).isEqualTo(1000));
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
        assertThatThrownBy(() -> cashprizeMapper.updateHostingShare(seasonId, 10_001, ADMIN))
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
        assertThat(created.hostingShareBp()).isEqualTo(1000);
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
    void splitAndHostingShareSetOnlyBeforeTheFirstDonation_REQ_048_16() {
        Long seasonId = startSeason().getId();
        cashprizeService.setEligible(seasonId, true, ADMIN);

        cashprizeService.setHostingShare(seasonId, 1500, ADMIN);
        CashprizeResponse split = cashprizeService.setSplit(seasonId, List.of(7000, 3000), ADMIN);
        assertThat(split.hostingShareBp()).isEqualTo(1500);
        assertThat(split.splitBp()).containsExactly(7000, 3000);

        donationMapper.insert(donation(seasonId, 100));
        assertThatThrownBy(() -> cashprizeService.setSplit(seasonId, List.of(10_000), ADMIN))
                .isInstanceOf(CashprizeHasDonationsException.class);
        assertThatThrownBy(() -> cashprizeService.setHostingShare(seasonId, 0, ADMIN))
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
}
