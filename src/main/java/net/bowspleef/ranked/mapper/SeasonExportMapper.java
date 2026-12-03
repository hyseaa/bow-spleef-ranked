package net.bowspleef.ranked.mapper;

import net.bowspleef.ranked.dto.SeasonMatchExportRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/** The lines of the export of a season's matches (spec 054). */
@Mapper
public interface SeasonExportMapper {

    /**
     * One row per player of each match of the season (REQ-054-02), ordered by the time it was played, the match,
     * the team and the player (REQ-054-06). The team's number follows the team ids, the order the match was
     * recorded in; the Elo comes from {@code elo_history} and the stats from {@code match_player_stat}, null when
     * absent (REQ-054-04).
     */
    @Select("SELECT m.id AS match_id, m.played_at, m.source, "
            + "t.team_number, tp.player_uuid, p.username, "
            + "t.score AS team_score, "
            + "(SELECT MAX(o.score) FROM team o WHERE o.match_id = m.id AND o.id <> t.id) AS opponent_score, "
            + "r.result, eh.elo_before, eh.elo_after, eh.elo_change, "
            + "s.stats->>'playtime_milliseconds' AS playtime_milliseconds, "
            + "s.stats->>'arrows_shot' AS arrows_shot, "
            + "s.stats->>'repulsors_used' AS repulsors_used, "
            + "s.stats->>'tripleshot_used' AS tripleshot_used, "
            + "s.stats->>'double_jumps_used' AS double_jumps_used "
            + "FROM match m "
            + "JOIN (SELECT id, match_id, score, "
            + "      ROW_NUMBER() OVER (PARTITION BY match_id ORDER BY id) AS team_number FROM team) t "
            + "  ON t.match_id = m.id "
            + "JOIN team_player tp ON tp.team_id = t.id "
            + "JOIN player p ON p.uuid = tp.player_uuid "
            + "LEFT JOIN player_match_result r ON r.match_id = m.id AND r.player_uuid = tp.player_uuid "
            + "LEFT JOIN elo_history eh ON eh.match_id = m.id AND eh.player_uuid = tp.player_uuid "
            + "LEFT JOIN match_player_stat s ON s.team_player_id = tp.id "
            + "WHERE m.ranked_season_id = #{seasonId} "
            + "ORDER BY m.played_at, m.id, t.team_number, tp.player_uuid")
    List<SeasonMatchExportRow> findSeasonMatchRows(Long seasonId);
}
