package net.bowspleef.ranked.exception;

/** Spec 048 (REQ-048-16): the split and the hosting share are set only before the first donation: mapped to {@code 409 CASHPRIZE_HAS_DONATIONS}. */
public class CashprizeHasDonationsException extends RuntimeException {
    public CashprizeHasDonationsException(String message) {
        super(message);
    }
}
