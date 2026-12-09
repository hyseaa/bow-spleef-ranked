package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Corrects a donation (REQ-048-17): each field left null is kept. A new donor is given by its name, with its
 * Discord id for a member or no id for a typed name.
 */
public record CashprizeDonationCorrection(@Pattern(regexp = "^\\d{1,32}$") String donorDiscordId,
                                          @Size(min = 1, max = 100) String donorName,
                                          @Positive Long amountCents,
                                          Boolean anonymous,
                                          @NotBlank @Pattern(regexp = "^\\d{1,32}$") String actorDiscordId) {
}
