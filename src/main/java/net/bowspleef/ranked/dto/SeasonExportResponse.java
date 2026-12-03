package net.bowspleef.ranked.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The export of a season (spec 054, REQ-054-03): its matches with their teams and players, and the Elo of every
 * player rated in it.
 */
public record SeasonExportResponse(List<Match> matches, List<Elo> elos) {

    public record Match(Long id, OffsetDateTime playedAt, List<Team> teams) {}

    public record Team(Integer score, List<Player> players) {}

    public record Player(UUID uuid, String name, Info info) {}

    /** The player's Elo in this match ({@code elo_history}) and the stats the client sent for them; null if absent. */
    public record Info(Integer eloBefore, Integer eloAfter, Integer eloChange, Map<String, Object> stats) {}

    public record Elo(UUID uuid, String name, Integer elo) {}
}
