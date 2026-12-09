package net.bowspleef.ranked.exception;

/** Spec 048 (REQ-048-17, REQ-048-18): the season's donations are closed (ended or frozen): mapped to {@code 409 CASHPRIZE_CLOSED}. */
public class CashprizeClosedException extends RuntimeException {
    public CashprizeClosedException(String message) {
        super(message);
    }
}
