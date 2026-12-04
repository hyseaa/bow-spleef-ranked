-- Spec 059: players found by their cached name, ignoring case (GET /api/v1/players/by-name/{name} and /search).
CREATE INDEX player_username_lower_idx ON player (LOWER(username) text_pattern_ops);
