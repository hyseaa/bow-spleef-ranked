package net.bowspleef.ranked.model;

/** The state of a ranked season (spec 069): created ahead, receiving ranked matches, or ended. */
public enum SeasonStatus {
    UPCOMING,
    ACTIVE,
    ENDED
}
