package net.bowspleef.ranked.dto;

import net.bowspleef.ranked.model.SeasonStatus;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * The cashprize of a season (spec 048): {@code open} when the season has not ended (upcoming or active, spec 069),
 * is eligible and not frozen, so that donations can be recorded; the season's status and planned start (spec 069). Amounts in cents, percentages in basis points (ADR-0055).
 */
public record CashprizeResponse(Long seasonId, String seasonName, String gameType, boolean eligible, boolean open,
                                int fundingShareBp, List<Integer> splitBp, long totalCents, long donationCount,
                                SeasonStatus seasonStatus, OffsetDateTime plannedStartsAt) {
}
