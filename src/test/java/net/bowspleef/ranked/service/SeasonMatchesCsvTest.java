package net.bowspleef.ranked.service;

import net.bowspleef.ranked.dto.SeasonMatchExportRow;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec 054: the CSV of a season's matches, without the database. */
class SeasonMatchesCsvTest {

    private static final String HEADER = "match_id,played_at,source,team,player_uuid,player_username,team_score,"
            + "opponent_score,result,elo_before,elo_after,elo_change,playtime_milliseconds,arrows_shot,"
            + "repulsors_used,tripleshot_used,double_jumps_used\r\n";

    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    @Test
    void theHeaderNamesTheColumnsInOrder_REQ_054_03() {
        assertThat(SeasonMatchesCsv.write(List.of())).isEqualTo(HEADER);
    }

    @Test
    void noMatchIsTheHeaderOnly_REQ_054_07() {
        assertThat(SeasonMatchesCsv.write(List.of()).split("\r\n")).hasSize(1);
    }

    @Test
    void aFullLineInColumnOrder_REQ_054_03() {
        SeasonMatchExportRow row = new SeasonMatchExportRow(42L, OffsetDateTime.parse("2026-11-20T21:05:03.250+01:00"),
                "hysea-server", 1, ALICE, "Alice", 3, 1, "WON", 1500, 1523, 23,
                "61000", "34", "2", "1", "9");

        assertThat(SeasonMatchesCsv.write(List.of(row))).isEqualTo(HEADER
                + "42,2026-11-20T20:05:03.250Z,hysea-server,1,00000000-0000-0000-0000-00000000000a,Alice,3,1,WON,"
                + "1500,1523,23,61000,34,2,1,9\r\n");
    }

    @Test
    void anAbsentValueIsAnEmptyField_REQ_054_04() {
        SeasonMatchExportRow row = new SeasonMatchExportRow(7L, OffsetDateTime.parse("2026-11-20T20:00:00Z"),
                "discord_bot", 2, ALICE, null, 0, 2, "LOST", null, null, null, null, null, null, null, null);

        assertThat(SeasonMatchesCsv.write(List.of(row))).endsWith(
                "7,2026-11-20T20:00:00Z,discord_bot,2,00000000-0000-0000-0000-00000000000a,,0,2,LOST,,,,,,,,\r\n");
    }

    @Test
    void fieldsAreQuotedAsRfc4180_REQ_054_05() {
        assertThat(SeasonMatchesCsv.escape("plain")).isEqualTo("plain");
        assertThat(SeasonMatchesCsv.escape("a,b")).isEqualTo("\"a,b\"");
        assertThat(SeasonMatchesCsv.escape("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
        assertThat(SeasonMatchesCsv.escape("two\nlines")).isEqualTo("\"two\nlines\"");
        assertThat(SeasonMatchesCsv.escape("Élodie")).isEqualTo("Élodie");
        assertThat(SeasonMatchesCsv.escape(null)).isEmpty();
    }

    @Test
    void theFileNameHoldsTheSeasonsIdAndName_REQ_054_01() {
        assertThat(SeasonMatchesCsv.fileName(3, "Season 3")).isEqualTo("season-3-season-3-matches.csv");
        assertThat(SeasonMatchesCsv.fileName(5, "  2v2 — Été!! ")).isEqualTo("season-5-2v2-t-matches.csv");
        assertThat(SeasonMatchesCsv.fileName(6, "———")).isEqualTo("season-6-matches.csv");
        assertThat(SeasonMatchesCsv.fileName(7, null)).isEqualTo("season-7-matches.csv");
    }
}
