package net.bowspleef.ranked.model;

import lombok.Data;

import java.time.OffsetDateTime;

/** The cashprize of a ranked season (spec 048, ADR-0055); amounts in cents, percentages in basis points. */
@Data
public class Cashprize {
    private Long rankedSeasonId;
    private boolean eligible;
    private int hostingShareBp;
    /** Set when the season was deactivated, with {@link #totalCents} and {@link #hostingCents} (REQ-048-10). */
    private OffsetDateTime frozenAt;
    private Long totalCents;
    private Long hostingCents;
    private OffsetDateTime updatedAt;
    private String updatedByDiscordId;
}
