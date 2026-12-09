package net.bowspleef.ranked.mapper;

import net.bowspleef.ranked.model.CashprizePrize;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/** The prizes frozen at the end of a season (spec 048, REQ-048-10, REQ-048-13). */
@Mapper
public interface CashprizePrizeMapper {

    @Insert("INSERT INTO cashprize_prize (ranked_season_id, position, player_uuid, share_bp, amount_cents) "
            + "VALUES (#{rankedSeasonId}, #{position}, #{playerUuid}, #{shareBp}, #{amountCents})")
    void insert(CashprizePrize prize);

    @Select("SELECT ranked_season_id, position, player_uuid, share_bp, amount_cents, paid_at, paid_by_discord_id "
            + "FROM cashprize_prize WHERE ranked_season_id = #{seasonId} ORDER BY position")
    List<CashprizePrize> findBySeason(Long seasonId);

    /** Marks a prize paid once; a second call keeps the first date. Returns the rows of that prize (0 or 1). */
    @Update("UPDATE cashprize_prize SET paid_at = COALESCE(paid_at, NOW()), "
            + "paid_by_discord_id = COALESCE(paid_by_discord_id, #{actor}) "
            + "WHERE ranked_season_id = #{seasonId} AND position = #{position}")
    int markPaid(@Param("seasonId") Long seasonId, @Param("position") int position,
                 @Param("actor") String actorDiscordId);
}
