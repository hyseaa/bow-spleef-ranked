package net.bowspleef.ranked.service;

import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.client.MatchWebhookClient;
import net.bowspleef.ranked.dto.CashprizeResponse;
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
}
