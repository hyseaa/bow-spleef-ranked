package net.bowspleef.ranked.service;

import net.bowspleef.ranked.exception.InvalidCashprizeShareException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec 048: the funding share, the prize pool and the shares, in cents and basis points (ADR-0055). */
class CashprizeMathTest {

    @Test
    void defaults_REQ_048_09_REQ_048_19() {
        assertThat(CashprizeMath.DEFAULT_FUNDING_SHARE_BP).isEqualTo(1000);
        assertThat(CashprizeMath.DEFAULT_SPLIT_BP)
                .containsExactly(5000, 2500, 1000, 500, 300, 200, 200, 100, 100, 100);
    }

    @Test
    void fundingTakenFirstThenSplitOnThePool_REQ_048_19() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(10_000, 1000, CashprizeMath.DEFAULT_SPLIT_BP, 10);
        assertThat(b.totalCents()).isEqualTo(10_000);
        assertThat(b.fundingCents()).isEqualTo(1_000);
        assertThat(b.poolCents()).isEqualTo(9_000);
        assertThat(b.shareCents()).containsExactly(4500L, 2250L, 900L, 450L, 270L, 180L, 180L, 90L, 90L, 90L);
        assertThat(b.prizesCents()).isEqualTo(9_000);
    }

    @Test
    void theCentsOfTheRoundingGoToTheFunding_REQ_048_06_REQ_048_19() {
        // $1,234.57 at 10 %: 12 345.7 → 12 345, pool 111 112; the shares round down to 111 110 in all
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(123_457, 1000, CashprizeMath.DEFAULT_SPLIT_BP, 10);
        assertThat(b.poolCents()).isEqualTo(111_112);
        assertThat(b.shareCents().get(0)).isEqualTo(55_556);
        assertThat(b.shareCents().get(1)).isEqualTo(27_778);
        assertThat(b.prizesCents()).isEqualTo(111_110);
        assertThat(b.fundingCents()).isEqualTo(12_347);
        assertThat(b.fundingCents() + b.prizesCents()).isEqualTo(b.totalCents());
    }

    @Test
    void oneCentGoesToTheFunding_REQ_048_19() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(1, 1000, CashprizeMath.DEFAULT_SPLIT_BP, 10);
        assertThat(b.poolCents()).isEqualTo(1);
        assertThat(b.shareCents().get(0)).isZero();
        assertThat(b.prizesCents()).isZero();
        assertThat(b.fundingCents()).isEqualTo(1);
    }

    @Test
    void zeroAndFullFundingShare_REQ_048_19() {
        CashprizeMath.Breakdown none = CashprizeMath.breakdown(5_000, 0, List.of(10_000), 1);
        assertThat(none.poolCents()).isEqualTo(5_000);
        assertThat(none.fundingCents()).isZero();
        CashprizeMath.Breakdown all = CashprizeMath.breakdown(5_000, 10_000, List.of(10_000), 1);
        assertThat(all.fundingCents()).isEqualTo(5_000);
        assertThat(all.poolCents()).isZero();
        assertThat(all.shareCents()).containsExactly(0L);
    }

    @Test
    void aSplitUnder100PercentLeavesTheRestToTheFunding_REQ_048_19() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(10_000, 0, List.of(6000, 2000), 2);
        assertThat(b.shareCents()).containsExactly(6000L, 2000L);
        assertThat(b.fundingCents()).isEqualTo(2000);
    }

    @Test
    void positionsWithNoPlayerGoToTheFunding_REQ_048_10_REQ_048_19() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(10_000, 0, CashprizeMath.DEFAULT_SPLIT_BP, 3);
        assertThat(b.shareCents()).hasSize(10);
        assertThat(b.prizesCents()).isEqualTo(5000 + 2500 + 1000);
        assertThat(b.fundingCents()).isEqualTo(1_500);
    }

    @Test
    void emptyPool_REQ_048_06() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(0, 1000, CashprizeMath.DEFAULT_SPLIT_BP, 10);
        assertThat(b.fundingCents()).isZero();
        assertThat(b.shareCents()).allMatch(c -> c == 0L);
        assertThat(b.prizesCents()).isZero();
    }

    @Test
    void validSplits_REQ_048_08() {
        assertThatCode(() -> CashprizeMath.validateSplit(CashprizeMath.DEFAULT_SPLIT_BP)).doesNotThrowAnyException();
        assertThatCode(() -> CashprizeMath.validateSplit(List.of(10_000))).doesNotThrowAnyException();
        assertThatCode(() -> CashprizeMath.validateSplit(List.of(5000, 0, 250))).doesNotThrowAnyException();
    }

    @Test
    void splitAbove100PercentRefused_REQ_048_08() {
        assertThatThrownBy(() -> CashprizeMath.validateSplit(List.of(5000, 5001)))
                .isInstanceOf(InvalidCashprizeShareException.class);
    }

    @Test
    void negativeShareRefused_REQ_048_08() {
        assertThatThrownBy(() -> CashprizeMath.validateSplit(List.of(5000, -1)))
                .isInstanceOf(InvalidCashprizeShareException.class);
    }

    @Test
    void emptyOrNullOrTooLongSplitRefused_REQ_048_08() {
        assertThatThrownBy(() -> CashprizeMath.validateSplit(List.of()))
                .isInstanceOf(InvalidCashprizeShareException.class);
        assertThatThrownBy(() -> CashprizeMath.validateSplit(null))
                .isInstanceOf(InvalidCashprizeShareException.class);
        assertThatThrownBy(() -> CashprizeMath.validateSplit(Arrays.asList(5000, null)))
                .isInstanceOf(InvalidCashprizeShareException.class);
        List<Integer> eleven = new ArrayList<>(Collections.nCopies(11, 100));
        assertThatThrownBy(() -> CashprizeMath.validateSplit(eleven))
                .isInstanceOf(InvalidCashprizeShareException.class);
    }

    @Test
    void fundingShareBounds_REQ_048_08() {
        assertThatCode(() -> CashprizeMath.validateFundingShare(0)).doesNotThrowAnyException();
        assertThatCode(() -> CashprizeMath.validateFundingShare(10_000)).doesNotThrowAnyException();
        assertThatThrownBy(() -> CashprizeMath.validateFundingShare(-1))
                .isInstanceOf(InvalidCashprizeShareException.class);
        assertThatThrownBy(() -> CashprizeMath.validateFundingShare(10_001))
                .isInstanceOf(InvalidCashprizeShareException.class);
    }
}
