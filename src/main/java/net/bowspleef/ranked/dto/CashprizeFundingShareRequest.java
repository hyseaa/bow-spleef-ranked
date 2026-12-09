package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotNull;

/** Sets the funding share of a season, in basis points (REQ-048-19). */
public record CashprizeFundingShareRequest(@NotNull Integer fundingShareBp, @NotBlank @Pattern(regexp = "^\\d{1,32}$") String actorDiscordId) {
}
