package net.bowspleef.ranked.model;

import lombok.Data;

import java.time.OffsetDateTime;

/** A tier list posted from the Activity, under its code (spec 056). */
@Data
public class TierList {
    private String code;
    private String name;
    private String authorDiscordId;
    /** The JSON array of the rows, as stored. */
    private String rowsJson;
    private OffsetDateTime createdAt;
}
