package net.bowspleef.ranked.exception;

/**
 * A split or a funding share of a cashprize out of bounds (spec 048, REQ-048-08): mapped to
 * {@code 400 INVALID_CASHPRIZE_SHARE}.
 */
public class InvalidCashprizeShareException extends RuntimeException {
    public InvalidCashprizeShareException(String message) {
        super(message);
    }
}
