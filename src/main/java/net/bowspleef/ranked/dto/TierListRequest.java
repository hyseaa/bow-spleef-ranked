package net.bowspleef.ranked.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** A tier list to keep (spec 056): its name, its author (a Discord user id) and its rows. */
public record TierListRequest(
        @NotBlank @Size(max = 64) String name,
        @NotBlank @Pattern(regexp = "^\\d{1,32}$") String authorDiscordId,
        @NotEmpty @Size(max = 12) List<@Valid TierListRow> rows
) {}
