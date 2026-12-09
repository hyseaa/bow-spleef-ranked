package net.bowspleef.ranked.dto;

import net.bowspleef.ranked.model.RatingAlgorithm;
import net.bowspleef.ranked.model.SeasonStatus;

import java.time.OffsetDateTime;

public record RankedSeasonResponse(Long id, String name, OffsetDateTime startsAt, OffsetDateTime endsAt, String gameType, boolean active,
                                   RatingAlgorithm ratingAlgorithm, SeasonStatus status, OffsetDateTime plannedStartsAt) {}
