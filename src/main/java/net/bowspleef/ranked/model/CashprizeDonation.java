package net.bowspleef.ranked.model;

import lombok.Data;

import java.time.OffsetDateTime;

/** A donation recorded by hand by the cashprize admin (spec 048); the system never handles the money. */
@Data
public class CashprizeDonation {
    private Long id;
    private Long rankedSeasonId;
    /** {@code null} for a donor typed by name. */
    private String donorDiscordId;
    private String donorName;
    private long amountCents;
    private boolean anonymous;
    private OffsetDateTime recordedAt;
    private String recordedByDiscordId;
    private OffsetDateTime deletedAt;
}
