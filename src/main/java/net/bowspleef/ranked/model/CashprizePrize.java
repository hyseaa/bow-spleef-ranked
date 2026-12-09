package net.bowspleef.ranked.model;

import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

/** A prize frozen at the end of a season: a position, its player and the amount owed (REQ-048-10, REQ-048-13). */
@Data
public class CashprizePrize {
    private Long rankedSeasonId;
    private int position;
    private UUID playerUuid;
    private int shareBp;
    private long amountCents;
    private OffsetDateTime paidAt;
    private String paidByDiscordId;
}
