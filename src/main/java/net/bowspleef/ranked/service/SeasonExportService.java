package net.bowspleef.ranked.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.bowspleef.ranked.config.MatchStatsSchemas;
import net.bowspleef.ranked.config.PublicApiProperties;
import net.bowspleef.ranked.dto.SeasonExport;
import net.bowspleef.ranked.dto.SeasonExportResponse;
import net.bowspleef.ranked.dto.SeasonMatchExportRow;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.mapper.SeasonExportMapper;
import net.bowspleef.ranked.model.RankedSeason;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The export of a season as JSON (spec 054), active or ended, as it stands now (REQ-054-09). */
@Slf4j
@Service
@RequiredArgsConstructor
public class SeasonExportService {

    private static final TypeReference<Map<String, Object>> STATS = new TypeReference<>() {};

    private final RankedSeasonMapper rankedSeasonMapper;
    private final SeasonExportMapper seasonExportMapper;
    private final ObjectMapper objectMapper;
    private final MatchStatsSchemas matchStatsSchemas;
    private final PublicApiProperties publicApi;

    @Transactional(readOnly = true)
    public SeasonExport export(Long seasonId) {
        RankedSeason season = rankedSeasonMapper.findById(seasonId).orElseThrow(() -> {
            log.warn("Cannot export season: not found for id={}", seasonId);
            return new RankedSeasonNotFoundException(seasonId);
        });
        List<SeasonExportResponse.Match> matches = group(seasonExportMapper.findSeasonMatchRows(seasonId));
        List<SeasonExportResponse.Elo> elos = seasonExportMapper.findSeasonElos(seasonId).stream()
                .map(e -> new SeasonExportResponse.Elo(e.getUuid(), e.getName(), e.getElo()))
                .toList();
        log.info("Season exported: id={}, matches={}, players rated={}", seasonId, matches.size(), elos.size());
        return new SeasonExport(fileName(seasonId, season.getName()),
                new SeasonExportResponse(statsSchemas(), matches, elos));
    }

    /**
     * The file name of a season's export (REQ-054-01): {@code season-<id>-<slug>.json}, the slug being the season's
     * name in lower case reduced to {@code [a-z0-9-]}; {@code season-<id>.json} when nothing is left.
     */
    static String fileName(long seasonId, String seasonName) {
        String slug = seasonName == null ? "" : seasonName.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return slug.isEmpty() ? "season-" + seasonId + ".json" : "season-" + seasonId + "-" + slug + ".json";
    }

    /** Each version of the match stats, as a string, to the absolute URL of its schema (REQ-067-09). */
    private Map<String, String> statsSchemas() {
        Map<String, String> urls = new LinkedHashMap<>();
        for (int version : matchStatsSchemas.versions()) {
            urls.put(String.valueOf(version), publicApi.publicBaseUrl() + MatchStatsSchemas.path(version));
        }
        return urls;
    }

    /** The rows, already in order (REQ-054-06), grouped into matches, teams and players in that order. */
    private List<SeasonExportResponse.Match> group(List<SeasonMatchExportRow> rows) {
        Map<Long, SeasonMatchExportRow> firstRowOfMatch = new LinkedHashMap<>();
        Map<Long, Map<Long, List<SeasonExportResponse.Player>>> teamsOfMatch = new LinkedHashMap<>();
        Map<Long, Integer> scoreOfTeam = new LinkedHashMap<>();
        for (SeasonMatchExportRow row : rows) {
            firstRowOfMatch.putIfAbsent(row.getMatchId(), row);
            scoreOfTeam.putIfAbsent(row.getTeamId(), row.getScore());
            teamsOfMatch.computeIfAbsent(row.getMatchId(), id -> new LinkedHashMap<>())
                    .computeIfAbsent(row.getTeamId(), id -> new ArrayList<>())
                    .add(new SeasonExportResponse.Player(row.getPlayerUuid(), row.getUsername(),
                            new SeasonExportResponse.Info(row.getEloBefore(), row.getEloAfter(), row.getEloChange(),
                                    stats(row))));
        }
        List<SeasonExportResponse.Match> matches = new ArrayList<>(firstRowOfMatch.size());
        firstRowOfMatch.forEach((matchId, first) -> {
            List<SeasonExportResponse.Team> teams = new ArrayList<>();
            teamsOfMatch.get(matchId).forEach((teamId, players) ->
                    teams.add(new SeasonExportResponse.Team(scoreOfTeam.get(teamId), List.copyOf(players))));
            matches.add(new SeasonExportResponse.Match(matchId, first.getPlayedAt(), List.copyOf(teams)));
        });
        return matches;
    }

    private Map<String, Object> stats(SeasonMatchExportRow row) {
        if (row.getStats() == null) {
            return null;
        }
        try {
            return objectMapper.readValue(row.getStats(), STATS);
        } catch (JsonProcessingException e) {
            log.warn("Unreadable stats left out of the export: match={}, player={}", row.getMatchId(), row.getPlayerUuid());
            return null;
        }
    }
}
