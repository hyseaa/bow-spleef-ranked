package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotNull;

/** Marks a season eligible for a cashprize or not (REQ-048-01); {@code actorDiscordId} is stored, not checked. */
public record CashprizeEligibilityRequest(@NotNull Boolean eligible, @NotBlank @Pattern(regexp = "^\\d{1,32}$") String actorDiscordId) {
}
