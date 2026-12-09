package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Sets the hosting share of a season, in basis points (REQ-048-19). */
public record CashprizeHostingShareRequest(@NotNull Integer hostingShareBp, @NotBlank String actorDiscordId) {
}
