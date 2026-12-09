package net.bowspleef.ranked.service;

import net.bowspleef.ranked.exception.InvalidCashprizeShareException;

import java.util.ArrayList;
import java.util.List;

/**
 * The arithmetic of a cashprize (spec 048, ADR-0055): amounts in whole cents, percentages in basis points
 * (1 % = 100). The funding share is taken first from the total, the split applies to the rest, the prize pool;
 * every step rounds down, so the shares never exceed the pool. Whatever no player receives (the cents of the
 * rounding, a split under 100 %, the positions with no player) goes to the funding too (user, 2026-12-09).
 */
public final class CashprizeMath {

    /** 100 % in basis points. */
    public static final int FULL_BP = 10_000;
    /** The split covers the top 10 at most. */
    public static final int MAX_POSITIONS = 10;
    /** REQ-048-19: 10 % of the donations fund the project unless the cashprize admin sets otherwise. */
    public static final int DEFAULT_FUNDING_SHARE_BP = 1000;
    /** REQ-048-09: top 1 50 %, top 2 25 %, top 3 10 %, top 4 5 %, top 5 3 %, top 6-7 2 %, top 8-10 1 %. */
    public static final List<Integer> DEFAULT_SPLIT_BP = List.of(5000, 2500, 1000, 500, 300, 200, 200, 100, 100, 100);

    private CashprizeMath() {
    }

    /**
     * The figures of a cashprize.
     *
     * @param fundingCents the funding share of the total and everything no player receives
     * @param poolCents the total minus the funding share: the base of the split
     * @param shareCents the amount of each position of the split, in its order, whether a player holds it or not
     * @param prizesCents what the players holding a position receive: {@code totalCents - fundingCents}
     */
    public record Breakdown(long totalCents, long fundingCents, long poolCents, List<Long> shareCents,
                            long prizesCents) {
    }

    /**
     * @param filledPositions how many positions, from the top, have a player (fewer than the split's length when
     *                        fewer players are rated)
     */
    public static Breakdown breakdown(long totalCents, int fundingShareBp, List<Integer> splitBp, int filledPositions) {
        long pool = totalCents - portion(totalCents, fundingShareBp);
        List<Long> shares = new ArrayList<>(splitBp.size());
        long distributed = 0;
        for (int i = 0; i < splitBp.size(); i++) {
            long share = portion(pool, splitBp.get(i));
            shares.add(share);
            if (i < filledPositions) {
                distributed += share;
            }
        }
        return new Breakdown(totalCents, totalCents - distributed, pool, List.copyOf(shares), distributed);
    }

    /** {@code amount × bp / 10 000}, rounded down. */
    public static long portion(long amountCents, int bp) {
        return Math.floorDiv(amountCents * bp, FULL_BP);
    }

    /** REQ-048-08: 1 to 10 positions, none negative, adding up to 100 % at most. */
    public static void validateSplit(List<Integer> splitBp) {
        if (splitBp == null || splitBp.isEmpty() || splitBp.size() > MAX_POSITIONS) {
            throw new InvalidCashprizeShareException("A split has 1 to " + MAX_POSITIONS + " positions");
        }
        long sum = 0;
        for (Integer bp : splitBp) {
            if (bp == null || bp < 0) {
                throw new InvalidCashprizeShareException("A share of the split cannot be negative or empty");
            }
            sum += bp;
        }
        if (sum > FULL_BP) {
            throw new InvalidCashprizeShareException("The shares of a split add up to 100 % at most, got "
                    + (sum / 100.0) + " %");
        }
    }

    /** REQ-048-08: a funding share from 0 % to 100 %. */
    public static void validateFundingShare(int fundingShareBp) {
        if (fundingShareBp < 0 || fundingShareBp > FULL_BP) {
            throw new InvalidCashprizeShareException("The funding share is from 0 % to 100 %, got "
                    + (fundingShareBp / 100.0) + " %");
        }
    }
}
