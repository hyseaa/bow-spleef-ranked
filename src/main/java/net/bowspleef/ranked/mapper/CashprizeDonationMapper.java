package net.bowspleef.ranked.mapper;

import net.bowspleef.ranked.model.CashprizeDonation;
import net.bowspleef.ranked.model.CashprizeDonationChange;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Optional;

/** The donations recorded for the cashprizes and their history (spec 048, REQ-048-04, REQ-048-12). */
@Mapper
public interface CashprizeDonationMapper {

    String COLUMNS = "id, ranked_season_id, donor_discord_id, donor_name, amount_cents, anonymous, recorded_at, "
            + "recorded_by_discord_id, deleted_at";

    @Insert("INSERT INTO cashprize_donation (ranked_season_id, donor_discord_id, donor_name, amount_cents, anonymous, "
            + "recorded_by_discord_id) VALUES (#{rankedSeasonId}, #{donorDiscordId}, #{donorName}, #{amountCents}, "
            + "#{anonymous}, #{recordedByDiscordId})")
    @Options(useGeneratedKeys = true, keyProperty = "id,recordedAt", keyColumn = "id,recorded_at")
    void insert(CashprizeDonation donation);

    @Select("SELECT " + COLUMNS + " FROM cashprize_donation WHERE id = #{id} AND deleted_at IS NULL")
    Optional<CashprizeDonation> findActiveById(Long id);

    /** The donations not deleted, newest first. */
    @Select("SELECT " + COLUMNS + " FROM cashprize_donation WHERE ranked_season_id = #{seasonId} "
            + "AND deleted_at IS NULL ORDER BY recorded_at DESC, id DESC LIMIT #{size} OFFSET #{offset}")
    List<CashprizeDonation> findBySeason(@Param("seasonId") Long seasonId, @Param("size") int size,
                                         @Param("offset") int offset);

    /** Spec 069, REQ-069-11: every donation of a season and its history, for the deletion of an upcoming season. */
    @Delete("DELETE FROM cashprize_donation_change WHERE donation_id IN "
            + "(SELECT id FROM cashprize_donation WHERE ranked_season_id = #{seasonId})")
    void deleteChangesBySeason(Long seasonId);

    @Delete("DELETE FROM cashprize_donation WHERE ranked_season_id = #{seasonId}")
    void deleteAllBySeason(Long seasonId);

    @Select("SELECT COUNT(*) FROM cashprize_donation WHERE ranked_season_id = #{seasonId} AND deleted_at IS NULL")
    long countBySeason(Long seasonId);

    /** The total of a season: the sum of its donations not deleted, 0 when none. */
    @Select("SELECT COALESCE(SUM(amount_cents), 0) FROM cashprize_donation "
            + "WHERE ranked_season_id = #{seasonId} AND deleted_at IS NULL")
    long totalBySeason(Long seasonId);

    @Update("UPDATE cashprize_donation SET donor_discord_id = #{donorDiscordId}, donor_name = #{donorName}, "
            + "amount_cents = #{amountCents}, anonymous = #{anonymous} WHERE id = #{id} AND deleted_at IS NULL")
    int update(CashprizeDonation donation);

    @Update("UPDATE cashprize_donation SET deleted_at = NOW() WHERE id = #{id} AND deleted_at IS NULL")
    int softDelete(Long id);

    @Insert("INSERT INTO cashprize_donation_change (donation_id, action, before, after, changed_by_discord_id) "
            + "VALUES (#{donationId}, #{action}, CAST(#{beforeJson} AS jsonb), CAST(#{afterJson} AS jsonb), "
            + "#{changedByDiscordId})")
    void insertChange(CashprizeDonationChange change);

    @Select("SELECT id, donation_id, action, before::text AS before_json, after::text AS after_json, changed_at, "
            + "changed_by_discord_id FROM cashprize_donation_change WHERE donation_id = #{donationId} ORDER BY id")
    List<CashprizeDonationChange> findChanges(Long donationId);
}
