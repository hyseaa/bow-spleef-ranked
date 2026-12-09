package net.bowspleef.ranked.exception;

/** Spec 048 (REQ-048-03): the donation link is not an https URL: mapped to {@code 400 INVALID_DONATION_LINK}. */
public class InvalidDonationLinkException extends RuntimeException {
    public InvalidDonationLinkException(String message) {
        super(message);
    }
}
