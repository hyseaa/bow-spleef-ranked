package net.bowspleef.ranked.exception;

/**
 * A cancellation is asked for a match of a game type that is not ranked (spec 068, REQ-068-01, ADR-0052):
 * code {@code MATCH_NOT_CANCELLABLE}, 422. Classic and lab matches are never rated, so a bad game there is
 * cheap to just replay instead.
 */
public class MatchNotCancellableException extends RuntimeException {
    public MatchNotCancellableException(Long id) {
        super("Match is not of a ranked game type, cannot be cancelled: " + id);
    }
}
