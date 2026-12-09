package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;

/** Sets the donation link shown by {@code /hy-cashprize donate} (REQ-048-03); a null link closes donations. */
public record CashprizeLinkRequest(String link, @NotBlank String actorDiscordId) {
}
