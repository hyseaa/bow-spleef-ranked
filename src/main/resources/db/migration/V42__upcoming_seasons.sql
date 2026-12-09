-- Spec 069: upcoming seasons. A season is upcoming while it is not active and has neither a start nor an end
-- date; it becomes active when it is started (starts_at set) and ended when deactivated (ends_at set).
ALTER TABLE ranked_season ADD COLUMN planned_starts_at TIMESTAMPTZ;

-- Every season before this migration has started (active or ended): one created without a start date gets the date of
-- its first match, else now, so that none is taken for an upcoming season.
UPDATE ranked_season s
SET starts_at = COALESCE((SELECT MIN(m.played_at) FROM match m WHERE m.ranked_season_id = s.id), NOW())
WHERE s.starts_at IS NULL;

-- At most one upcoming season per game type (REQ-069-09).
CREATE UNIQUE INDEX uq_ranked_season_upcoming ON ranked_season (game_type)
    WHERE starts_at IS NULL AND NOT active AND ends_at IS NULL;

-- An active season always has a start date, so an upcoming one is never taken for an active one.
ALTER TABLE ranked_season ADD CONSTRAINT ck_ranked_season_active_started CHECK (NOT active OR starts_at IS NOT NULL);
