package net.bowspleef.ranked.model;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class Match {
    private Long id;
    private String gameType;
    private String source;
    private OffsetDateTime playedAt;
    private Long rankedSeasonId;
    private String idempotencyKey;
    /** The modifiers of the game as a JSON object (spec 010), or null when the match carries none. */
    private String modifiers;
    /** A private game of a custom server's party (spec 038, ADR-0036): left out of the stats and the lists. */
    private boolean privateMatch;
    /** When the match was cancelled by agreement (spec 068, ADR-0052); null while it stands. */
    private OffsetDateTime cancelledAt;
}
