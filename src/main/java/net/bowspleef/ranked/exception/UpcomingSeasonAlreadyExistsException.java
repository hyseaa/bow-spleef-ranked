package net.bowspleef.ranked.exception;

/** Spec 069, REQ-069-09: a game type has at most one upcoming season: mapped to {@code 409 UPCOMING_SEASON_ALREADY_EXISTS}. */
public class UpcomingSeasonAlreadyExistsException extends RuntimeException {
    public UpcomingSeasonAlreadyExistsException(String gameType) {
        super("An upcoming ranked season already exists for game type: " + gameType);
    }
}
