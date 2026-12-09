package net.bowspleef.ranked.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * What {@code /hy-cashprize show} displays (REQ-048-06, REQ-048-13): the total, the hosting share taken first, the
 * prize pool, the part not distributed and each position of the split with its amount and its player (today's
 * holder for a running season, the frozen one for an ended season). {@code frozenAt} is set for an ended season.
 */
public record CashprizeSummaryResponse(Long seasonId, String seasonName, boolean open, OffsetDateTime frozenAt,
                                       long totalCents, int hostingShareBp, long hostingCents, long poolCents,
                                       long notDistributedCents, List<CashprizePositionResponse> positions) {
}
