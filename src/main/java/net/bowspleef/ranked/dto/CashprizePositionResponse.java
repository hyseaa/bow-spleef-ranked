package net.bowspleef.ranked.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/** A position of a cashprize's split; {@code playerUuid} null when no player holds it, {@code paidAt} once paid. */
public record CashprizePositionResponse(int position, int shareBp, long amountCents, UUID playerUuid,
                                        String username, OffsetDateTime paidAt) {
}
