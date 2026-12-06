package net.bowspleef.ranked.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The export of a season (spec 054, REQ-054-03): its matches with their teams and players, and the Elo of every
 * player rated in it. Since spec 067 it starts with the version of its own format and the absolute URL of the JSON
 * Schema of each version of the match stats (REQ-067-08, REQ-067-09).
 */
public record SeasonExportResponse(int formatVersion, Map<String, String> statsSchemas, List<Match> matches,
                                   List<Elo> elos) {

    /** The version of this envelope (REQ-067-08): raised by any change of its shape, not of the stats it carries. */
    public static final int FORMAT_VERSION = 1;

    /** An export of the current format. */
    public SeasonExportResponse(Map<String, String> statsSchemas, List<Match> matches, List<Elo> elos) {
        this(FORMAT_VERSION, statsSchemas, matches, elos);
    }

    public record Match(Long id, OffsetDateTime playedAt, List<Team> teams) {}

    public record Team(Integer score, List<Player> players) {}

    public record Player(UUID uuid, String name, Info info) {}

    /** The player's Elo in this match ({@code elo_history}) and the stats the client sent for them; null if absent. */
    public record Info(Integer eloBefore, Integer eloAfter, Integer eloChange, Map<String, Object> stats) {}

    public record Elo(UUID uuid, String name, Integer elo) {}
}
