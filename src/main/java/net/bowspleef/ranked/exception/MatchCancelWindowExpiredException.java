package net.bowspleef.ranked.exception;

/**
 * A cancellation is asked for a match recorded more than an hour ago (spec 068, REQ-068-03, ADR-0052):
 * code {@code MATCH_CANCEL_WINDOW_EXPIRED}, 422.
 */
public class MatchCancelWindowExpiredException extends RuntimeException {
    public MatchCancelWindowExpiredException(Long id) {
        super("Match recorded more than an hour ago, no longer cancellable: " + id);
    }
}
