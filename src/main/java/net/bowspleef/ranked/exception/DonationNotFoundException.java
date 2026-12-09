package net.bowspleef.ranked.exception;

/** Spec 048: no donation (not deleted) with this id: mapped to {@code 404 DONATION_NOT_FOUND}. */
public class DonationNotFoundException extends RuntimeException {
    public DonationNotFoundException(String message) {
        super(message);
    }
}
