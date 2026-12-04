package net.bowspleef.ranked.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** A kept tier list, under its code (spec 056). */
public record TierListResponse(
        String code,
        String name,
        String authorDiscordId,
        List<TierListRow> rows,
        OffsetDateTime createdAt
) {}
