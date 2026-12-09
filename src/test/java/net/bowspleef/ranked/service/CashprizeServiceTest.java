package net.bowspleef.ranked.service;

import net.bowspleef.ranked.exception.CashprizeHasDonationsException;
import net.bowspleef.ranked.exception.CashprizeNotFoundException;
import net.bowspleef.ranked.exception.InvalidCashprizeShareException;
import net.bowspleef.ranked.exception.InvalidDonationLinkException;
import net.bowspleef.ranked.exception.SeasonNotActiveException;
import net.bowspleef.ranked.mapper.CashprizeDonationMapper;
import net.bowspleef.ranked.mapper.CashprizeMapper;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.model.Cashprize;
import net.bowspleef.ranked.model.RankedSeason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Spec 048: the cashprize's settings, without a database. */
@ExtendWith(MockitoExtension.class)
class CashprizeServiceTest {

    private static final String ADMIN = "111";

    @Mock
    private CashprizeMapper cashprizeMapper;
    @Mock
    private CashprizeDonationMapper donationMapper;
    @Mock
    private RankedSeasonMapper rankedSeasonMapper;

    @InjectMocks
    private CashprizeService service;

    private static RankedSeason season(boolean active) {
        RankedSeason s = new RankedSeason();
        s.setId(7L);
        s.setName("Season 7");
        s.setGameType("bowspleef_1v1");
        s.setActive(active);
        // a season that is not active has ended (an upcoming one has no start date, spec 069)
        s.setStartsAt(java.time.OffsetDateTime.parse("2026-07-16T20:00:00Z"));
        s.setEndsAt(active ? null : java.time.OffsetDateTime.parse("2026-10-16T20:00:00Z"));
        return s;
    }

    private static Cashprize cashprize(boolean eligible) {
        Cashprize c = new Cashprize();
        c.setRankedSeasonId(7L);
        c.setEligible(eligible);
        c.setFundingShareBp(1000);
        return c;
    }

    @Test
    void anEndedSeasonCannotBeMadeEligible() {
        when(rankedSeasonMapper.findById(7L)).thenReturn(Optional.of(season(false)));
        when(cashprizeMapper.lockBySeasonId(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.setEligible(7L, true, ADMIN)).isInstanceOf(SeasonNotActiveException.class);
        verify(cashprizeMapper, never()).insert(any());
    }

    @Test
    void notEligibleWithNoCashprizeIsNotFound_REQ_048_01() {
        when(rankedSeasonMapper.findById(7L)).thenReturn(Optional.of(season(true)));
        when(cashprizeMapper.lockBySeasonId(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.setEligible(7L, false, ADMIN)).isInstanceOf(CashprizeNotFoundException.class);
    }

    @Test
    void splitRefusedAfterTheFirstDonation_REQ_048_16() {
        when(cashprizeMapper.lockBySeasonId(7L)).thenReturn(Optional.of(cashprize(true)));
        when(donationMapper.countBySeason(7L)).thenReturn(1L);

        assertThatThrownBy(() -> service.setSplit(7L, List.of(10_000), ADMIN))
                .isInstanceOf(CashprizeHasDonationsException.class);
        assertThatThrownBy(() -> service.setFundingShare(7L, 500, ADMIN))
                .isInstanceOf(CashprizeHasDonationsException.class);
        verify(cashprizeMapper, never()).insertSplitShare(any(), anyInt(), anyInt());
        verify(cashprizeMapper, never()).updateFundingShare(any(), anyInt(), any());
    }

    @Test
    void invalidSharesRefusedBeforeAnyWrite_REQ_048_08() {
        assertThatThrownBy(() -> service.setSplit(7L, List.of(9000, 2000), ADMIN))
                .isInstanceOf(InvalidCashprizeShareException.class);
        assertThatThrownBy(() -> service.setFundingShare(7L, 10_001, ADMIN))
                .isInstanceOf(InvalidCashprizeShareException.class);
        verify(cashprizeMapper, never()).lockBySeasonId(any());
    }

    @Test
    void anIneligibleSeasonIsNotFound_REQ_048_01() {
        when(cashprizeMapper.findBySeasonId(7L)).thenReturn(Optional.of(cashprize(false)));
        assertThatThrownBy(() -> service.getCashprize(7L)).isInstanceOf(CashprizeNotFoundException.class);
    }

    @Test
    void donationLinkMustBeHttps_REQ_048_03() {
        assertThatCode(() -> CashprizeService.validateLink("https://paypal.me/someone")).doesNotThrowAnyException();
        assertThatThrownBy(() -> CashprizeService.validateLink("http://paypal.me/someone"))
                .isInstanceOf(InvalidDonationLinkException.class);
        assertThatThrownBy(() -> CashprizeService.validateLink("paypal.me/someone"))
                .isInstanceOf(InvalidDonationLinkException.class);
        assertThatThrownBy(() -> CashprizeService.validateLink("https://exa mple.com"))
                .isInstanceOf(InvalidDonationLinkException.class);
        assertThatThrownBy(() -> CashprizeService.validateLink("https://x.com/" + "a".repeat(500)))
                .isInstanceOf(InvalidDonationLinkException.class);
    }

    @Test
    void blankLinkClosesDonations_REQ_048_03() {
        assertThat(service.setDonationLink("  ", ADMIN)).isNull();
        verify(cashprizeMapper).updateDonationLink(null, ADMIN);
        assertThat(service.setDonationLink(" https://paypal.me/x ", ADMIN)).isEqualTo("https://paypal.me/x");
    }
}
