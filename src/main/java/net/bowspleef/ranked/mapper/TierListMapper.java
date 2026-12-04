package net.bowspleef.ranked.mapper;

import net.bowspleef.ranked.model.TierList;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.Optional;

@Mapper
public interface TierListMapper {

    /** Inserts the tier list unless its code is taken; returns the number of rows inserted (0 or 1). */
    @Insert("INSERT INTO tier_list (code, name, author_discord_id, rows) "
            + "VALUES (#{code}, #{name}, #{authorDiscordId}, CAST(#{rowsJson} AS jsonb)) ON CONFLICT (code) DO NOTHING")
    int insertIfFree(TierList tierList);

    @Select("SELECT code, name, author_discord_id, rows::text AS rows_json, created_at FROM tier_list WHERE code = #{code}")
    Optional<TierList> findByCode(String code);
}
