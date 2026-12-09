package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Sets the split of a season: the share of each position from the top, in basis points (REQ-048-08). */
public record CashprizeSplitRequest(@NotNull List<Integer> sharesBp, @NotBlank @Pattern(regexp = "^\\d{1,32}$") String actorDiscordId) {
}
