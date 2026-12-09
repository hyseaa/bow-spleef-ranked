package net.bowspleef.ranked.mapper;

import net.bowspleef.ranked.model.Cashprize;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Optional;

/** The cashprizes of the seasons, their split and the donation link (spec 048, ADR-0055). */
@Mapper
public interface CashprizeMapper {

    String COLUMNS = "ranked_season_id, eligible, funding_share_bp, frozen_at, total_cents, funding_cents, "
            + "updated_at, updated_by_discord_id";

    @Insert("INSERT INTO cashprize (ranked_season_id, eligible, funding_share_bp, updated_by_discord_id) "
            + "VALUES (#{rankedSeasonId}, #{eligible}, #{fundingShareBp}, #{updatedByDiscordId})")
    void insert(Cashprize cashprize);

    @Select("SELECT " + COLUMNS + " FROM cashprize WHERE ranked_season_id = #{seasonId}")
    Optional<Cashprize> findBySeasonId(Long seasonId);

    /** Locks the cashprize's row until the transaction ends: donations and the freeze go one at a time. */
    @Select("SELECT " + COLUMNS + " FROM cashprize WHERE ranked_season_id = #{seasonId} FOR UPDATE")
    Optional<Cashprize> lockBySeasonId(Long seasonId);

    @Select("SELECT " + COLUMNS + " FROM cashprize WHERE eligible ORDER BY ranked_season_id DESC")
    List<Cashprize> findEligible();

    @Update("UPDATE cashprize SET eligible = #{eligible}, updated_at = NOW(), updated_by_discord_id = #{actor} "
            + "WHERE ranked_season_id = #{seasonId}")
    int updateEligible(@Param("seasonId") Long seasonId, @Param("eligible") boolean eligible,
                       @Param("actor") String actorDiscordId);

    @Update("UPDATE cashprize SET funding_share_bp = #{bp}, updated_at = NOW(), updated_by_discord_id = #{actor} "
            + "WHERE ranked_season_id = #{seasonId}")
    int updateFundingShare(@Param("seasonId") Long seasonId, @Param("bp") int fundingShareBp,
                           @Param("actor") String actorDiscordId);

    @Update("UPDATE cashprize SET frozen_at = NOW(), total_cents = #{total}, funding_cents = #{funding} "
            + "WHERE ranked_season_id = #{seasonId} AND frozen_at IS NULL")
    int freeze(@Param("seasonId") Long seasonId, @Param("total") long totalCents,
               @Param("funding") long fundingCents);

    @Select("SELECT share_bp FROM cashprize_split_share WHERE ranked_season_id = #{seasonId} ORDER BY position")
    List<Integer> findSplit(Long seasonId);

    @Update("DELETE FROM cashprize_split_share WHERE ranked_season_id = #{seasonId}")
    void deleteSplit(Long seasonId);

    /** Spec 069, REQ-069-11: the cashprize of an upcoming season deleted with it (its split deleted first). */
    @Delete("DELETE FROM cashprize WHERE ranked_season_id = #{seasonId}")
    void delete(Long seasonId);

    @Insert("INSERT INTO cashprize_split_share (ranked_season_id, position, share_bp) "
            + "VALUES (#{seasonId}, #{position}, #{bp})")
    void insertSplitShare(@Param("seasonId") Long seasonId, @Param("position") int position, @Param("bp") int shareBp);

    @Select("SELECT donation_link FROM cashprize_setting WHERE id = 1")
    String findDonationLink();

    @Update("UPDATE cashprize_setting SET donation_link = #{link}, updated_at = NOW(), "
            + "updated_by_discord_id = #{actor} WHERE id = 1")
    void updateDonationLink(@Param("link") String link, @Param("actor") String actorDiscordId);
}
