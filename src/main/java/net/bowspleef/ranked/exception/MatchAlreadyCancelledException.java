package net.bowspleef.ranked.exception;

/** A match already cancelled is cancelled again (spec 068, ADR-0052): code {@code MATCH_ALREADY_CANCELLED}, 409. */
public class MatchAlreadyCancelledException extends RuntimeException {
    public MatchAlreadyCancelledException(Long id) {
        super("Match already cancelled: " + id);
    }
}
