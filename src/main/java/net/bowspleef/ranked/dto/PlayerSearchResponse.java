package net.bowspleef.ranked.dto;

import java.util.UUID;

/** A player found by part of its cached name (spec 059); {@code discordId} is null when not verified. */
public record PlayerSearchResponse(UUID uuid, String username, String discordId) {}
