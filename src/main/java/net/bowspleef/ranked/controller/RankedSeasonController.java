package net.bowspleef.ranked.controller;

import net.bowspleef.ranked.dto.RankedSeasonRequest;
import net.bowspleef.ranked.dto.RankedSeasonResponse;
import net.bowspleef.ranked.dto.SeasonExport;
import net.bowspleef.ranked.service.RankedSeasonService;
import net.bowspleef.ranked.service.SeasonExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1/ranked-seasons")
@RequiredArgsConstructor
@Tag(name = "Ranked Seasons", description = "Ranked season management")
public class RankedSeasonController {

    /** The number of matches in a season's export (spec 054), so a client need not parse the CSV to count them. */
    static final String MATCH_COUNT_HEADER = "Export-Match-Count";

    private final RankedSeasonService rankedSeasonService;
    private final SeasonExportService seasonExportService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new ranked season")
    public RankedSeasonResponse createSeason(@Valid @RequestBody RankedSeasonRequest request) {
        log.info("Call to API: POST /api/v1/ranked-seasons with parameters: request={}", request);
        RankedSeasonResponse response = rankedSeasonService.createSeason(request);
        log.info("Call to API: POST /api/v1/ranked-seasons completed");
        return response;
    }

    @GetMapping
    @Operation(summary = "List all ranked seasons")
    public List<RankedSeasonResponse> getAllSeasons() {
        log.info("Call to API: GET /api/v1/ranked-seasons with no parameters");
        List<RankedSeasonResponse> response = rankedSeasonService.getAllSeasons();
        log.info("Call to API: GET /api/v1/ranked-seasons completed");
        return response;
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a ranked season by ID")
    public RankedSeasonResponse getSeason(@PathVariable Long id) {
        log.info("Call to API: GET /api/v1/ranked-seasons/{} with parameters: id={}", id, id);
        RankedSeasonResponse response = rankedSeasonService.getSeason(id);
        log.info("Call to API: GET /api/v1/ranked-seasons/{} completed", id);
        return response;
    }

    @PostMapping("/{id}/deactivate")
    @Operation(summary = "Deactivate a ranked season")
    public RankedSeasonResponse deactivateSeason(@PathVariable Long id) {
        log.info("Call to API: POST /api/v1/ranked-seasons/{}/deactivate with parameters: id={}", id, id);
        RankedSeasonResponse response = rankedSeasonService.deactivateSeason(id);
        log.info("Call to API: POST /api/v1/ranked-seasons/{}/deactivate completed", id);
        return response;
    }

    @GetMapping(value = "/{id}/matches/export", produces = "text/csv")
    @Operation(summary = "Export the matches of a season as CSV",
            description = "One line per player per match of the season (spec 054), as an attachment; the header "
                    + "`Export-Match-Count` gives the number of matches. `404` for an unknown season.")
    public ResponseEntity<byte[]> exportSeasonMatches(@PathVariable Long id) {
        log.info("Call to API: GET /api/v1/ranked-seasons/{}/matches/export with parameters: id={}", id, id);
        SeasonExport export = seasonExportService.export(id);
        log.info("Call to API: GET /api/v1/ranked-seasons/{}/matches/export completed: matches={}, bytes={}",
                id, export.matchCount(), export.csv().length);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(export.fileName()).build().toString())
                .header(MATCH_COUNT_HEADER, String.valueOf(export.matchCount()))
                .body(export.csv());
    }
}
