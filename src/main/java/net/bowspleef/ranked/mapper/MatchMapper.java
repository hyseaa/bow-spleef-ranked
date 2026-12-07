package net.bowspleef.ranked.mapper;

import net.bowspleef.ranked.model.Match;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Mapper
public interface MatchMapper {

    // clock_timestamp(), not NOW(): NOW() is the start of the transaction, and a ranked match must be dated
    // after it has obtained the season lock so that played_at order is the order in which it was rated (KI-28).
    @Insert("INSERT INTO match (game_type, source, played_at, idempotency_key, modifiers, is_private) "
            + "VALUES (#{gameType}, #{source}, clock_timestamp(), #{idempotencyKey}, CAST(#{modifiers, jdbcType=VARCHAR} AS jsonb), #{privateMatch})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Match match);

    @Update("UPDATE match SET ranked_season_id = #{rankedSeasonId} WHERE id = #{matchId}")
    void updateRankedSeasonId(@Param("matchId") Long matchId, @Param("rankedSeasonId") Long rankedSeasonId);

    @Select("SELECT id, game_type, source, played_at, ranked_season_id, modifiers::text AS modifiers, "
            + "is_private AS private_match, cancelled_at FROM match WHERE id = #{id}")
    Optional<Match> findById(Long id);

    /**
     * The matches of a game type, newest first; the private ones only with {@code includePrivate} (spec 038); a
     * cancelled match never appears here (spec 068, ADR-0052), as a deleted one never does either.
     */
    @Select("SELECT id, game_type, source, played_at, ranked_season_id FROM match WHERE game_type = #{gameType} "
            + "AND (#{includePrivate} OR NOT is_private) AND cancelled_at IS NULL "
            + "ORDER BY played_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<Match> findByGameType(@Param("gameType") String gameType, @Param("includePrivate") boolean includePrivate,
                               @Param("limit") int limit, @Param("offset") int offset);

    @Select("SELECT COUNT(*) FROM match WHERE game_type = #{gameType} AND (#{includePrivate} OR NOT is_private) "
            + "AND cancelled_at IS NULL")
    long countByGameType(@Param("gameType") String gameType, @Param("includePrivate") boolean includePrivate);

    @Delete("DELETE FROM match WHERE id = #{id}")
    int deleteById(Long id);

    /** Soft-cancels a match (spec 068, ADR-0052); 0 rows affected when it was already cancelled. */
    @Update("UPDATE match SET cancelled_at = clock_timestamp() WHERE id = #{id} AND cancelled_at IS NULL")
    int cancel(@Param("id") Long id);

    /** A season's matches in rating order; a cancelled match is skipped, exactly as a deleted one is (ADR-0009). */
    @Select("SELECT id, game_type, source, played_at, ranked_season_id FROM match "
            + "WHERE ranked_season_id = #{seasonId} AND cancelled_at IS NULL ORDER BY played_at ASC, id ASC")
    List<Match> findByRankedSeasonId(@Param("seasonId") Long seasonId);

    @Select("SELECT id, game_type, source, played_at, ranked_season_id, idempotency_key FROM match "
            + "WHERE source = #{source} AND idempotency_key = #{key}")
    Optional<Match> findByIdempotencyKey(@Param("source") String source, @Param("key") String key);

    /**
     * A player's own ranked matches recorded less than an hour ago and not already cancelled, newest first
     * (spec 068): feeds the plugin's {@code /cancel} menu. {@code cutoff} is {@code OffsetDateTime.now().minusHours(1)}.
     */
    @Select("SELECT DISTINCT m.id, m.game_type, m.source, m.played_at, m.ranked_season_id FROM match m "
            + "JOIN game_types gt ON gt.name = m.game_type "
            + "JOIN team t ON t.match_id = m.id "
            + "JOIN team_player tp ON tp.team_id = t.id "
            + "WHERE tp.player_uuid = #{playerUuid} AND gt.ranked AND m.played_at > #{cutoff} "
            + "AND m.cancelled_at IS NULL ORDER BY m.played_at DESC")
    List<Match> findCancellableForPlayer(@Param("playerUuid") UUID playerUuid,
                                         @Param("cutoff") OffsetDateTime cutoff);

    /**
     * Takes a transaction-scoped advisory lock on (source, key), so that two requests carrying the same
     * idempotency key are processed one after the other (spec 002). Released at commit or rollback.
     */
    @Select("SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(#{source} || ':' || #{key}, 0))) AS locked")
    int lockIdempotencyKey(@Param("source") String source, @Param("key") String key);
}
