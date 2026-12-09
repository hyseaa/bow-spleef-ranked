package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;

/** A write that carries nothing but who made it (REQ-048-13: a prize marked paid). */
public record CashprizeActorRequest(@NotBlank String actorDiscordId) {
}
