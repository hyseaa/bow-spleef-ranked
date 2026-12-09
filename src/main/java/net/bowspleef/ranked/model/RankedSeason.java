package net.bowspleef.ranked.model;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class RankedSeason {
    private Long id;
    private String name;
    private OffsetDateTime startsAt;
    private OffsetDateTime endsAt;
    private String gameType;
    private boolean active;
    private boolean eloDirty;
    private RatingAlgorithm ratingAlgorithm;
    /** Spec 069: the start shown for an upcoming season, never acted on (null when none). */
    private OffsetDateTime plannedStartsAt;

    /** Spec 069: derived from the dates, as V42's index and check define it. */
    public SeasonStatus status() {
        if (active) {
            return SeasonStatus.ACTIVE;
        }
        return startsAt == null && endsAt == null ? SeasonStatus.UPCOMING : SeasonStatus.ENDED;
    }
}
