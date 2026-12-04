package net.bowspleef.ranked.dto;

import java.util.List;

/**
 * The ranked matches of a season in which two players were on opposite teams, newest first, and their summary over
 * the whole season; everything from {@code player}'s side (spec 059).
 */
public record HeadToHeadResponse(
        PlayerSummaryResponse player,
        PlayerSummaryResponse opponent,
        Long seasonId,
        String seasonName,
        HeadToHeadSummaryResponse summary,
        List<HeadToHeadMatchResponse> content,
        int page,
        int size,
        long total,
        int totalPages
) {}
