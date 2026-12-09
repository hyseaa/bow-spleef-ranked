package net.bowspleef.ranked.exception;

/** Spec 069: only an upcoming season can be started or deleted: mapped to {@code 409 SEASON_NOT_UPCOMING}. */
public class SeasonNotUpcomingException extends RuntimeException {
    public SeasonNotUpcomingException(Long seasonId) {
        super("Season " + seasonId + " is not upcoming: it has already started");
    }
}
