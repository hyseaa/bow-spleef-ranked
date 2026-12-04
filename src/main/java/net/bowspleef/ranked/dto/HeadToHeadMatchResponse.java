package net.bowspleef.ranked.dto;

import java.time.OffsetDateTime;

public record HeadToHeadMatchResponse(
        Long matchId,
        OffsetDateTime playedAt,
        int score,
        int opponentScore,
        Integer eloChange,
        Integer opponentEloChange,
        boolean hasReplay
) {}
