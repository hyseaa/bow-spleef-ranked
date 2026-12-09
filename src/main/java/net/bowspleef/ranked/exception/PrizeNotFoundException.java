package net.bowspleef.ranked.exception;

/** Spec 048 (REQ-048-13): the season is not frozen or the position has no prize: mapped to {@code 404 PRIZE_NOT_FOUND}. */
public class PrizeNotFoundException extends RuntimeException {
    public PrizeNotFoundException(String message) {
        super(message);
    }
}
