package net.bowspleef.ranked.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.bowspleef.ranked.dto.SeasonExport;
import net.bowspleef.ranked.dto.SeasonMatchExportRow;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.mapper.SeasonExportMapper;
import net.bowspleef.ranked.model.RankedSeason;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** The export of a season's matches as CSV (spec 054), active or ended, as it stands now (REQ-054-09). */
@Slf4j
@Service
@RequiredArgsConstructor
public class SeasonExportService {

    private final RankedSeasonMapper rankedSeasonMapper;
    private final SeasonExportMapper seasonExportMapper;

    @Transactional(readOnly = true)
    public SeasonExport export(Long seasonId) {
        RankedSeason season = rankedSeasonMapper.findById(seasonId).orElseThrow(() -> {
            log.warn("Cannot export season: not found for id={}", seasonId);
            return new RankedSeasonNotFoundException(seasonId);
        });
        List<SeasonMatchExportRow> rows = seasonExportMapper.findSeasonMatchRows(seasonId);
        long matchCount = rows.stream().map(SeasonMatchExportRow::getMatchId).distinct().count();
        byte[] csv = SeasonMatchesCsv.write(rows).getBytes(StandardCharsets.UTF_8);
        log.info("Season exported: id={}, matches={}, lines={}, bytes={}", seasonId, matchCount, rows.size(), csv.length);
        return new SeasonExport(SeasonMatchesCsv.fileName(seasonId, season.getName()), matchCount, csv);
    }
}
