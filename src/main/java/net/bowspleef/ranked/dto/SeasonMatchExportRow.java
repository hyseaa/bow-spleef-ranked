package net.bowspleef.ranked.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One player of one match of a season's export (spec 054). The Elo, the username and the stats (the JSON text of
 * {@code match_player_stat.stats}) may be null.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SeasonMatchExportRow {
    private Long matchId;
    private OffsetDateTime playedAt;
    private Long teamId;
    private Integer score;
    private UUID playerUuid;
    private String username;
    private Integer eloBefore;
    private Integer eloAfter;
    private Integer eloChange;
    private String stats;
}
