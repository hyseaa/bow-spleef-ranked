package net.bowspleef.ranked.dto;

import net.bowspleef.ranked.model.SeasonStatus;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * What {@code /hy-cashprize show} displays (REQ-048-06, REQ-048-13, REQ-048-19): the total; the funding, its share of
 * the total and everything no player receives; the prize pool the split applies to; what the players receive
 * ({@code prizesCents}, so that {@code fundingCents + prizesCents == totalCents}); and each position of the split with
 * its amount and its player (today's holder for a running season, the frozen one for an ended season).
 * {@code frozenAt} is set for an ended season. Spec 069: the season's status and planned start; an upcoming season
 * has no player and each position shows what it will receive.
 */
public record CashprizeSummaryResponse(Long seasonId, String seasonName, boolean open, OffsetDateTime frozenAt,
                                       long totalCents, int fundingShareBp, long fundingCents, long poolCents,
                                       long prizesCents, List<CashprizePositionResponse> positions,
                                       SeasonStatus seasonStatus, OffsetDateTime plannedStartsAt) {
}
