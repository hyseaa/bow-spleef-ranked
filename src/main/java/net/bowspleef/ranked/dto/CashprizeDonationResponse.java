package net.bowspleef.ranked.dto;

import java.time.OffsetDateTime;

/**
 * A recorded donation (spec 048). The donor of an anonymous donation is returned too: the bot shows "Anonymous"
 * (REQ-048-14), the API keeping the donor for the maintainer.
 */
public record CashprizeDonationResponse(Long id, Long seasonId, String donorDiscordId, String donorName,
                                        boolean anonymous, long amountCents, OffsetDateTime recordedAt) {
}
