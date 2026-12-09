package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Records a donation the cashprize admin received (REQ-048-04): {@code donorDiscordId} for a member, null for a
 * name typed by the admin; the amount in cents.
 */
public record CashprizeDonationRequest(@Pattern(regexp = "^\\d{1,32}$") String donorDiscordId,
                                       @NotBlank @Size(max = 100) String donorName,
                                       @NotNull @Positive Long amountCents,
                                       boolean anonymous,
                                       @NotBlank @Pattern(regexp = "^\\d{1,32}$") String actorDiscordId) {
}
