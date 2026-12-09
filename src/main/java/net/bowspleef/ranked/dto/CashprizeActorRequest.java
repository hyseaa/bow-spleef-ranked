package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** A write that carries nothing but who made it (REQ-048-13: a prize marked paid). */
public record CashprizeActorRequest(@NotBlank @Pattern(regexp = "^\\d{1,32}$") String actorDiscordId) {
}
