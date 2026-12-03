package net.bowspleef.ranked.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One line of the export of a season's matches (spec 054): one player of one match. Every field but the match,
 * the team and the player may be null; the stats are the texts of {@code match_player_stat.stats}.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SeasonMatchExportRow {
    private Long matchId;
    private OffsetDateTime playedAt;
    private String source;
    private Integer teamNumber;
    private UUID playerUuid;
    private String username;
    private Integer teamScore;
    private Integer opponentScore;
    private String result;
    private Integer eloBefore;
    private Integer eloAfter;
    private Integer eloChange;
    private String playtimeMilliseconds;
    private String arrowsShot;
    private String repulsorsUsed;
    private String tripleshotUsed;
    private String doubleJumpsUsed;
}
