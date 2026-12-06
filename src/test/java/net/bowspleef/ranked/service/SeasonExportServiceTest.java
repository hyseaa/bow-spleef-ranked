package net.bowspleef.ranked.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import net.bowspleef.ranked.config.MatchStatsSchemas;
import net.bowspleef.ranked.config.PublicApiProperties;
import net.bowspleef.ranked.dto.SeasonEloExportRow;
import net.bowspleef.ranked.dto.SeasonExport;
import net.bowspleef.ranked.dto.SeasonExportResponse;
import net.bowspleef.ranked.dto.SeasonMatchExportRow;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.mapper.SeasonExportMapper;
import net.bowspleef.ranked.model.RankedSeason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SeasonExportServiceTest {

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final OffsetDateTime T = OffsetDateTime.parse("2026-11-20T20:00:00Z");

    @Mock
    private RankedSeasonMapper rankedSeasonMapper;
    @Mock
    private SeasonExportMapper seasonExportMapper;
    @Mock
    private MatchStatsSchemas schemas;
    private SeasonExportService service;

    @BeforeEach
    void setUp() {
        lenient().when(schemas.versions()).thenReturn(List.of(1, 2, 3));
        service = new SeasonExportService(rankedSeasonMapper, seasonExportMapper, new ObjectMapper(), schemas,
                new PublicApiProperties("http://api.example:8085/"));
    }

    @Test
    void anUnknownSeasonIsNotFound_REQ_054_08() {
        when(rankedSeasonMapper.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.export(9L)).isInstanceOf(RankedSeasonNotFoundException.class);
        verifyNoInteractions(seasonExportMapper);
    }

    @Test
    void theFileNameHoldsTheSeasonsIdAndName_REQ_054_01() {
        assertThat(SeasonExportService.fileName(3, "Season 3")).isEqualTo("season-3-season-3.json");
        assertThat(SeasonExportService.fileName(5, "  2v2 — Été!! ")).isEqualTo("season-5-2v2-t.json");
        assertThat(SeasonExportService.fileName(6, "———")).isEqualTo("season-6.json");
        assertThat(SeasonExportService.fileName(7, null)).isEqualTo("season-7.json");
    }

    @Test
    void rowsAreGroupedIntoMatchesTeamsAndPlayersInOrder_REQ_054_03_REQ_054_06() {
        season(3L, "Season 3");
        when(seasonExportMapper.findSeasonMatchRows(3L)).thenReturn(List.of(
                new SeasonMatchExportRow(1L, T, 10L, 3, A, "Alice", 1000, 1020, 20, "{\"arrows_shot\": 34}"),
                new SeasonMatchExportRow(1L, T, 11L, 1, B, null, 1000, 985, -15, null),
                new SeasonMatchExportRow(2L, T, 20L, 0, B, null, null, null, null, "not json")));
        when(seasonExportMapper.findSeasonElos(3L)).thenReturn(List.of(new SeasonEloExportRow(A, "Alice", 1020)));

        SeasonExport export = service.export(3L);

        assertThat(export.fileName()).isEqualTo("season-3-season-3.json");
        List<SeasonExportResponse.Match> matches = export.body().matches();
        assertThat(matches).extracting(SeasonExportResponse.Match::id).containsExactly(1L, 2L);
        assertThat(matches.get(0).teams()).extracting(SeasonExportResponse.Team::score).containsExactly(3, 1);
        SeasonExportResponse.Player alice = matches.get(0).teams().get(0).players().get(0);
        assertThat(alice).isEqualTo(new SeasonExportResponse.Player(A, "Alice",
                new SeasonExportResponse.Info(1000, 1020, 20, Map.of("arrows_shot", 34))));
        assertThat(matches.get(0).teams().get(1).players().get(0).info().stats()).isNull();
        assertThat(matches.get(1).teams().get(0).players().get(0).info().stats()).isNull();
        assertThat(export.body().elos()).containsExactly(new SeasonExportResponse.Elo(A, "Alice", 1020));
    }

    @Test
    void noMatchIsEmptyLists_REQ_054_07() {
        season(4L, "S");
        when(seasonExportMapper.findSeasonMatchRows(4L)).thenReturn(List.of());
        when(seasonExportMapper.findSeasonElos(4L)).thenReturn(List.of());

        SeasonExportResponse body = service.export(4L).body();

        assertThat(body.matches()).isEmpty();
        assertThat(body.elos()).isEmpty();
    }

    private void season(long id, String name) {
        RankedSeason season = new RankedSeason();
        season.setId(id);
        season.setName(name);
        when(rankedSeasonMapper.findById(id)).thenReturn(Optional.of(season));
    }

    @Test
    void theExportStartsWithItsFormatVersionAndTheStatsSchemas_REQ_067_08_REQ_067_09() {
        season(3L, "Season 3");
        when(seasonExportMapper.findSeasonMatchRows(3L)).thenReturn(List.of());
        when(seasonExportMapper.findSeasonElos(3L)).thenReturn(List.of());

        SeasonExportResponse body = service.export(3L).body();

        assertThat(body.formatVersion()).isEqualTo(1);
        assertThat(body.statsSchemas()).containsExactly(
                Map.entry("1", "http://api.example:8085/schemas/match-stats/1.json"),
                Map.entry("2", "http://api.example:8085/schemas/match-stats/2.json"),
                Map.entry("3", "http://api.example:8085/schemas/match-stats/3.json"));
        assertThat(body.matches()).isEmpty();
    }

    @Test
    void aStatsObjectKeepsItsVersion_REQ_067_10() {
        season(3L, "Season 3");
        when(seasonExportMapper.findSeasonMatchRows(3L)).thenReturn(List.of(
                new SeasonMatchExportRow(1L, T, 10L, 1, A, "Alice", 1000, 1020, 20,
                        "{\"stats_version\": 3, \"arrows\": [[100, 1.0]]}")));
        when(seasonExportMapper.findSeasonElos(3L)).thenReturn(List.of());

        Map<String, Object> stats = service.export(3L).body().matches().get(0).teams().get(0).players().get(0).info().stats();

        assertThat(stats).containsEntry("stats_version", 3).containsKey("arrows");
    }
}
