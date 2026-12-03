package net.bowspleef.ranked.service;

import net.bowspleef.ranked.dto.SeasonExport;
import net.bowspleef.ranked.dto.SeasonMatchExportRow;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.mapper.SeasonExportMapper;
import net.bowspleef.ranked.model.RankedSeason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SeasonExportServiceTest {

    @Mock
    private RankedSeasonMapper rankedSeasonMapper;
    @Mock
    private SeasonExportMapper seasonExportMapper;
    @InjectMocks
    private SeasonExportService service;

    @Test
    void anUnknownSeasonIsNotFound_REQ_054_08() {
        when(rankedSeasonMapper.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.export(9L)).isInstanceOf(RankedSeasonNotFoundException.class);
        verifyNoInteractions(seasonExportMapper);
    }

    @Test
    void theExportCountsDistinctMatchesAndNamesItsFile_REQ_054_01() {
        RankedSeason season = new RankedSeason();
        season.setId(3L);
        season.setName("Season 3");
        when(rankedSeasonMapper.findById(3L)).thenReturn(Optional.of(season));
        when(seasonExportMapper.findSeasonMatchRows(3L)).thenReturn(List.of(row(1L), row(1L), row(2L), row(2L)));

        SeasonExport export = service.export(3L);

        assertThat(export.fileName()).isEqualTo("season-3-season-3-matches.csv");
        assertThat(export.matchCount()).isEqualTo(2);
        assertThat(new String(export.csv(), StandardCharsets.UTF_8).split("\r\n")).hasSize(5);
    }

    private static SeasonMatchExportRow row(long matchId) {
        SeasonMatchExportRow row = new SeasonMatchExportRow();
        row.setMatchId(matchId);
        row.setPlayerUuid(UUID.randomUUID());
        return row;
    }
}
