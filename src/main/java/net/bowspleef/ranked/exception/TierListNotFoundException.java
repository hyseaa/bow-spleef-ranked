package net.bowspleef.ranked.exception;

/** No tier list under this code (spec 056). */
public class TierListNotFoundException extends RuntimeException {
    public TierListNotFoundException(String code) {
        super("No tier list with code '" + code + "'");
    }
}
