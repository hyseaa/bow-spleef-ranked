package net.bowspleef.ranked.dto;

import lombok.Data;

/** What the matches between two players gave the first one, counted as spec 035 counts them (spec 059). */
@Data
public class HeadToHeadSummaryRow {
    private long matchesWon;
    private long matchesLost;
    private long matchesDrawn;
    private long gamesWon;
    private long gamesLost;
}
