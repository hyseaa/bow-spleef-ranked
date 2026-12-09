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

/** Spec 048: the hosting share, the prize pool and the shares, in cents and basis points (ADR-0055). */
class CashprizeMathTest {

    @Test
    void defaults_REQ_048_09_REQ_048_19() {
        assertThat(CashprizeMath.DEFAULT_HOSTING_SHARE_BP).isEqualTo(1000);
        assertThat(CashprizeMath.DEFAULT_SPLIT_BP)
                .containsExactly(5000, 2500, 1000, 500, 300, 200, 200, 100, 100, 100);
    }

    @Test
    void hostingTakenFirstThenSplitOnThePool_REQ_048_19() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(10_000, 1000, CashprizeMath.DEFAULT_SPLIT_BP, 10);
        assertThat(b.totalCents()).isEqualTo(10_000);
        assertThat(b.hostingCents()).isEqualTo(1_000);
        assertThat(b.poolCents()).isEqualTo(9_000);
        assertThat(b.shareCents()).containsExactly(4500L, 2250L, 900L, 450L, 270L, 180L, 180L, 90L, 90L, 90L);
        assertThat(b.notDistributedCents()).isZero();
    }

    @Test
    void roundsDownAtEachStepAndNeverExceedsThePool_REQ_048_06() {
        // 1 234,57 $ at 10 %: hosting 12 345.7 → 12 345; pool 111 112.
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(123_457, 1000, CashprizeMath.DEFAULT_SPLIT_BP, 10);
        assertThat(b.hostingCents()).isEqualTo(12_345);
        assertThat(b.poolCents()).isEqualTo(111_112);
        assertThat(b.shareCents().get(0)).isEqualTo(55_556);
        assertThat(b.shareCents().get(1)).isEqualTo(27_778);
        long sum = b.shareCents().stream().mapToLong(Long::longValue).sum();
        assertThat(sum).isLessThanOrEqualTo(b.poolCents());
        assertThat(b.notDistributedCents()).isEqualTo(b.poolCents() - sum);
    }

    @Test
    void oneCent_REQ_048_06() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(1, 1000, CashprizeMath.DEFAULT_SPLIT_BP, 10);
        assertThat(b.hostingCents()).isZero();
        assertThat(b.poolCents()).isEqualTo(1);
        assertThat(b.shareCents().get(0)).isZero();
        assertThat(b.notDistributedCents()).isEqualTo(1);
    }

    @Test
    void zeroAndFullHostingShare_REQ_048_19() {
        assertThat(CashprizeMath.breakdown(5_000, 0, List.of(10_000), 1).poolCents()).isEqualTo(5_000);
        CashprizeMath.Breakdown all = CashprizeMath.breakdown(5_000, 10_000, List.of(10_000), 1);
        assertThat(all.hostingCents()).isEqualTo(5_000);
        assertThat(all.poolCents()).isZero();
        assertThat(all.shareCents()).containsExactly(0L);
    }

    @Test
    void splitUnder100PercentLeavesTheRestNotDistributed_REQ_048_06() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(10_000, 0, List.of(6000, 2000), 2);
        assertThat(b.shareCents()).containsExactly(6000L, 2000L);
        assertThat(b.notDistributedCents()).isEqualTo(2000);
    }

    @Test
    void positionsWithNoPlayerAreNotDistributed_REQ_048_10() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(10_000, 0, CashprizeMath.DEFAULT_SPLIT_BP, 3);
        assertThat(b.shareCents()).hasSize(10);
        assertThat(b.notDistributedCents()).isEqualTo(10_000 - 5000 - 2500 - 1000);
    }

    @Test
    void emptyPool_REQ_048_06() {
        CashprizeMath.Breakdown b = CashprizeMath.breakdown(0, 1000, CashprizeMath.DEFAULT_SPLIT_BP, 10);
        assertThat(b.hostingCents()).isZero();
        assertThat(b.shareCents()).allMatch(c -> c == 0L);
        assertThat(b.notDistributedCents()).isZero();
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
    void hostingShareBounds_REQ_048_08() {
        assertThatCode(() -> CashprizeMath.validateHostingShare(0)).doesNotThrowAnyException();
        assertThatCode(() -> CashprizeMath.validateHostingShare(10_000)).doesNotThrowAnyException();
        assertThatThrownBy(() -> CashprizeMath.validateHostingShare(-1))
                .isInstanceOf(InvalidCashprizeShareException.class);
        assertThatThrownBy(() -> CashprizeMath.validateHostingShare(10_001))
                .isInstanceOf(InvalidCashprizeShareException.class);
    }
}
