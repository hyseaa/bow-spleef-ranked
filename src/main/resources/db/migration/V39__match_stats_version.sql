-- Spec 067, ADR-0051: every stored stats object without a stats_version gets one, from its shape. No other key or
-- value changes. The plugin writes stats_version itself from spec 067 on; this migration is the only place where the
-- API reads the stats (ADR-0014).
--   1: the counts sent before specs 061 and 062 (arrows_shot, ...)                               (REQ-067-03)
--   2: specs 061 and 062: arrows and repulsors as pairs, double_jumps as times                    (REQ-067-03)
--   3: spec 063: double_jumps as [time, {yaw, pitch, push_h, push_y, push_yaw, trigger}]          (REQ-067-03)
--   no double jump at all: shapes 2 and 3 read the same; the version of the match's other players, else 3 (REQ-067-04)
--   any other shape: left without a version, with a warning in the log                            (REQ-067-05)

CREATE FUNCTION v39_every(list JSONB, kind TEXT) RETURNS BOOLEAN AS $$
    SELECT jsonb_typeof(list) = 'array'
       AND NOT EXISTS (SELECT 1 FROM jsonb_array_elements(list) e WHERE jsonb_typeof(e) <> kind);
$$ LANGUAGE SQL IMMUTABLE;

CREATE FUNCTION v39_shape(stats JSONB) RETURNS TEXT AS $$
BEGIN
    IF stats ? 'arrows_shot' THEN
        RETURN '1';
    END IF;
    IF v39_every(stats -> 'arrows', 'array') AND v39_every(stats -> 'repulsors', 'array')
            AND v39_every(stats -> 'triple_shots', 'number') AND jsonb_typeof(stats -> 'double_jumps') = 'array' THEN
        IF jsonb_array_length(stats -> 'double_jumps') = 0 THEN
            RETURN 'ambiguous';
        END IF;
        IF v39_every(stats -> 'double_jumps', 'number') THEN
            RETURN '2';
        END IF;
        IF v39_every(stats -> 'double_jumps', 'array') AND NOT EXISTS (
                SELECT 1 FROM jsonb_array_elements(stats -> 'double_jumps') e
                WHERE jsonb_typeof(e -> 1) IS DISTINCT FROM 'object') THEN
            RETURN '3';
        END IF;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql IMMUTABLE;

CREATE TEMPORARY TABLE v39_shapes AS
SELECT s.team_player_id, t.match_id, tp.player_uuid, v39_shape(s.stats) AS shape
FROM match_player_stat s
JOIN team_player tp ON tp.id = s.team_player_id
JOIN team t ON t.id = tp.team_id
WHERE NOT s.stats ? 'stats_version';

-- REQ-067-04: an ambiguous object takes the version decided for another player of its match, else 3
UPDATE v39_shapes a
SET shape = COALESCE((SELECT MAX(o.shape) FROM v39_shapes o
                      WHERE o.match_id = a.match_id AND o.shape IN ('2', '3')), '3')
WHERE a.shape = 'ambiguous';

UPDATE match_player_stat s
SET stats = jsonb_build_object('stats_version', v.shape::INTEGER) || s.stats
FROM v39_shapes v
WHERE v.team_player_id = s.team_player_id AND v.shape IN ('1', '2', '3');

DO $$
DECLARE
    r RECORD;
BEGIN
    FOR r IN SELECT match_id, player_uuid FROM v39_shapes WHERE shape IS NULL ORDER BY match_id, player_uuid LOOP
        RAISE WARNING 'V39: stats without a known shape left without stats_version: match=%, player=%', r.match_id, r.player_uuid;
    END LOOP;
END $$;

DROP TABLE v39_shapes;
DROP FUNCTION v39_shape(JSONB);
DROP FUNCTION v39_every(JSONB, TEXT);
