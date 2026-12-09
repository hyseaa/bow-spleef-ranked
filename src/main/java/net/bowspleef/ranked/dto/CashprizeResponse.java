package net.bowspleef.ranked.dto;

import java.util.List;

/**
 * The cashprize of a season (spec 048): {@code open} when the season is active, eligible and not frozen, so that
 * donations can be recorded. Amounts in cents, percentages in basis points (ADR-0055).
 */
public record CashprizeResponse(Long seasonId, String seasonName, String gameType, boolean eligible, boolean open,
                                int fundingShareBp, List<Integer> splitBp, long totalCents, long donationCount) {
}
