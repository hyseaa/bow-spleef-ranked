package net.bowspleef.ranked.service;

import net.bowspleef.ranked.dto.SeasonMatchExportRow;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * The CSV of a season's matches (spec 054): a header, then one line per player per match, comma-separated, CRLF
 * line ends, fields quoted as RFC 4180 does (REQ-054-03 to REQ-054-05). Free of Spring and of the database.
 */
public final class SeasonMatchesCsv {

    /** The columns, in their order (REQ-054-03). */
    public static final List<String> HEADER = List.of(
            "match_id", "played_at", "source", "team", "player_uuid", "player_username",
            "team_score", "opponent_score", "result", "elo_before", "elo_after", "elo_change",
            "playtime_milliseconds", "arrows_shot", "repulsors_used", "tripleshot_used", "double_jumps_used");

    private static final String LINE_END = "\r\n";

    private SeasonMatchesCsv() {
    }

    /** The whole file: the header, then the rows as given (the query orders them, REQ-054-06). */
    public static String write(List<SeasonMatchExportRow> rows) {
        StringBuilder out = new StringBuilder();
        out.append(line(HEADER));
        for (SeasonMatchExportRow row : rows) {
            out.append(line(Arrays.asList(
                    text(row.getMatchId()),
                    row.getPlayedAt() == null ? ""
                            : DateTimeFormatter.ISO_INSTANT.format(row.getPlayedAt().withOffsetSameInstant(ZoneOffset.UTC)),
                    row.getSource(),
                    text(row.getTeamNumber()),
                    text(row.getPlayerUuid()),
                    row.getUsername(),
                    text(row.getTeamScore()),
                    text(row.getOpponentScore()),
                    row.getResult(),
                    text(row.getEloBefore()),
                    text(row.getEloAfter()),
                    text(row.getEloChange()),
                    row.getPlaytimeMilliseconds(),
                    row.getArrowsShot(),
                    row.getRepulsorsUsed(),
                    row.getTripleshotUsed(),
                    row.getDoubleJumpsUsed())));
        }
        return out.toString();
    }

    /**
     * The file name of a season's export (REQ-054-01): {@code season-<id>-<slug>-matches.csv}, the slug being the
     * season's name in lower case reduced to {@code [a-z0-9-]}; {@code season-<id>-matches.csv} when nothing is left.
     */
    public static String fileName(long seasonId, String seasonName) {
        String slug = seasonName == null ? "" : seasonName.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return slug.isEmpty()
                ? "season-" + seasonId + "-matches.csv"
                : "season-" + seasonId + "-" + slug + "-matches.csv";
    }

    /** A field as RFC 4180 writes it: null is empty; quoted when it holds a comma, a quote or a line end. */
    static String escape(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static String line(List<String> fields) {
        return fields.stream().map(SeasonMatchesCsv::escape).collect(Collectors.joining(",")) + LINE_END;
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }
}
