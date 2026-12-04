package net.bowspleef.ranked.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/** One match between two players on opposite teams, from the first player's side (spec 059). */
@Data
public class HeadToHeadMatchRow {
    private Long matchId;
    private OffsetDateTime playedAt;
    private int score;
    private int opponentScore;
    private Integer eloChange;
    private Integer opponentEloChange;
    private boolean hasReplay;
}
