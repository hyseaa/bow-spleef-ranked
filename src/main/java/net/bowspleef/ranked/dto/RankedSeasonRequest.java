package net.bowspleef.ranked.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

import java.time.OffsetDateTime;

/**
 * A season to create: active at once, or {@code upcoming} (spec 069), then with an optional planned start in the
 * future, only shown (REQ-069-10).
 */
public record RankedSeasonRequest(
        @NotBlank String name,
        @NotBlank String gameType,
        boolean upcoming,
        OffsetDateTime plannedStartsAt
) {
    public RankedSeasonRequest(String name, String gameType) {
        this(name, gameType, false, null);
    }

    @JsonIgnore
    @AssertTrue(message = "a planned start is only for an upcoming season, and in the future")
    public boolean isPlannedStartValid() {
        return plannedStartsAt == null || (upcoming && plannedStartsAt.isAfter(OffsetDateTime.now()));
    }
}
