package net.bowspleef.ranked.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** One Row of a tier list, in its order: its label, its color (#rrggbb) and its players, in their order. */
public record TierListRow(
        @NotNull @Size(max = 32) String label,
        @NotNull @Pattern(regexp = "^#[0-9a-fA-F]{6}$") String color,
        @NotNull @Size(max = 500) List<@NotNull UUID> items
) {}
