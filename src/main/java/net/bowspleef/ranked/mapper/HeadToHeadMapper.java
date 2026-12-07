package net.bowspleef.ranked.mapper;

import net.bowspleef.ranked.dto.HeadToHeadMatchRow;
import net.bowspleef.ranked.dto.HeadToHeadSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.UUID;

/** The matches of a season in which two players were on opposite teams (spec 059). */
@Mapper
public interface HeadToHeadMapper {

    /** The matches of the season where {@code player}'s team and another team of the same match hold the two. */
    String MATCHES_FROM = "FROM match m "
            + "JOIN team ta ON ta.match_id = m.id "
            + "JOIN team_player tpa ON tpa.team_id = ta.id AND tpa.player_uuid = #{player} "
            + "JOIN team tb ON tb.match_id = m.id AND tb.id <> ta.id "
            + "JOIN team_player tpb ON tpb.team_id = tb.id AND tpb.player_uuid = #{opponent} ";
    // spec 068, ADR-0052: a cancelled match is left out, the same way a deleted one already is.
    String MATCHES_WHERE = "WHERE m.ranked_season_id = #{seasonId} AND m.cancelled_at IS NULL ";
    String MATCHES = MATCHES_FROM + MATCHES_WHERE;

    @Select("SELECT m.id AS match_id, m.played_at, ta.score, tb.score AS opponent_score, "
            + "eha.elo_change, ehb.elo_change AS opponent_elo_change, "
            + "EXISTS (SELECT 1 FROM match_replay mr WHERE mr.match_id = m.id) AS has_replay "
            + MATCHES_FROM
            + "LEFT JOIN elo_history eha ON eha.match_id = m.id AND eha.player_uuid = #{player} "
            + "LEFT JOIN elo_history ehb ON ehb.match_id = m.id AND ehb.player_uuid = #{opponent} "
            + MATCHES_WHERE
            + "ORDER BY m.played_at DESC, m.id DESC "
            + "LIMIT #{size} OFFSET #{offset}")
    List<HeadToHeadMatchRow> findMatches(@Param("player") UUID player, @Param("opponent") UUID opponent,
                                         @Param("seasonId") Long seasonId, @Param("size") int size,
                                         @Param("offset") int offset);

    @Select("SELECT COUNT(*) " + MATCHES)
    long countMatches(@Param("player") UUID player, @Param("opponent") UUID opponent, @Param("seasonId") Long seasonId);

    @Select("SELECT COUNT(*) FILTER (WHERE r.result = 'WON') AS matches_won, "
            + "COUNT(*) FILTER (WHERE r.result = 'LOST') AS matches_lost, "
            + "COUNT(*) FILTER (WHERE r.result = 'DRAWN') AS matches_drawn, "
            + "COALESCE(SUM(r.games_won), 0) AS games_won, "
            + "COALESCE(SUM(r.games_lost), 0) AS games_lost "
            + "FROM player_match_result r "
            + "WHERE r.player_uuid = #{player} AND r.match_id IN (SELECT m.id " + MATCHES + ")")
    HeadToHeadSummaryRow summary(@Param("player") UUID player, @Param("opponent") UUID opponent,
                                 @Param("seasonId") Long seasonId);
}
