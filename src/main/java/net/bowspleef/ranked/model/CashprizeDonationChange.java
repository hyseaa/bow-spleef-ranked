package net.bowspleef.ranked.model;

import lombok.Data;

import java.time.OffsetDateTime;

/** A correction or a deletion of a donation, with the donation before and after as JSON (REQ-048-12). */
@Data
public class CashprizeDonationChange {
    public static final String CORRECTED = "CORRECTED";
    public static final String DELETED = "DELETED";

    private Long id;
    private Long donationId;
    private String action;
    private String beforeJson;
    private String afterJson;
    private OffsetDateTime changedAt;
    private String changedByDiscordId;
}
