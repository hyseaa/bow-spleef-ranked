package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Sets the donation link shown by {@code /hy-cashprize donate} (REQ-048-03); a null link closes donations. */
public record CashprizeLinkRequest(String link, @NotBlank @Pattern(regexp = "^\\d{1,32}$") String actorDiscordId) {
}
