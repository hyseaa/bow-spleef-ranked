package net.bowspleef.ranked.exception;

/** Spec 048: the season has no cashprize or is not eligible: mapped to {@code 404 CASHPRIZE_NOT_FOUND}. */
public class CashprizeNotFoundException extends RuntimeException {
    public CashprizeNotFoundException(String message) {
        super(message);
    }
}
