package net.bowspleef.ranked.exception;

/** Spec 048: an ended season cannot be marked eligible: mapped to {@code 409 SEASON_NOT_ACTIVE}. */
public class SeasonNotActiveException extends RuntimeException {
    public SeasonNotActiveException(String message) {
        super(message);
    }
}
