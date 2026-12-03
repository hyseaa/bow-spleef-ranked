package net.bowspleef.ranked.mapper;

import net.bowspleef.ranked.dto.SeasonEloExportRow;
import net.bowspleef.ranked.dto.SeasonMatchExportRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/** What the export of a season reads (spec 054). */
@Mapper
public interface SeasonExportMapper {

    /**
     * One row per player of each match of the season (REQ-054-02), ordered by the time it was played, the match,
     * the team (the order it was recorded in) and the player (REQ-054-06); the Elo and the stats are null when
     * absent (REQ-054-04).
     */
    @Select("SELECT m.id AS match_id, m.played_at, t.id AS team_id, t.score, "
            + "tp.player_uuid, p.username, eh.elo_before, eh.elo_after, eh.elo_change, s.stats::text AS stats "
            + "FROM match m "
            + "JOIN team t ON t.match_id = m.id "
            + "JOIN team_player tp ON tp.team_id = t.id "
            + "JOIN player p ON p.uuid = tp.player_uuid "
            + "LEFT JOIN elo_history eh ON eh.match_id = m.id AND eh.player_uuid = tp.player_uuid "
            + "LEFT JOIN match_player_stat s ON s.team_player_id = tp.id "
            + "WHERE m.ranked_season_id = #{seasonId} "
            + "ORDER BY m.played_at, m.id, t.id, tp.player_uuid")
    List<SeasonMatchExportRow> findSeasonMatchRows(Long seasonId);

    /** Every player rated in the season, the highest Elo first, ties by UUID (REQ-054-13). */
    @Select("SELECT pse.player_uuid AS uuid, p.username AS name, pse.elo "
            + "FROM player_season_elo pse JOIN player p ON p.uuid = pse.player_uuid "
            + "WHERE pse.ranked_season_id = #{seasonId} "
            + "ORDER BY pse.elo DESC, pse.player_uuid")
    List<SeasonEloExportRow> findSeasonElos(Long seasonId);
}
