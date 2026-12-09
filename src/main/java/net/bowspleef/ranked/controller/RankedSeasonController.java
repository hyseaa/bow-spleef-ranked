package net.bowspleef.ranked.controller;

import net.bowspleef.ranked.dto.RankedSeasonRequest;
import net.bowspleef.ranked.dto.RankedSeasonResponse;
import net.bowspleef.ranked.dto.SeasonExport;
import net.bowspleef.ranked.dto.SeasonExportResponse;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1/ranked-seasons")
@RequiredArgsConstructor
@Tag(name = "Ranked Seasons", description = "Ranked season management")
public class RankedSeasonController {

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

    @PostMapping("/{id}/start")
    @Operation(summary = "Start an upcoming ranked season",
            description = "Spec 069: active from now. `409 SEASON_NOT_UPCOMING` for a season already started, "
                    + "`409 ACTIVE_SEASON_ALREADY_EXISTS` while its game type has an active season.")
    public RankedSeasonResponse startSeason(@PathVariable Long id) {
        log.info("Call to API: POST /api/v1/ranked-seasons/{}/start with parameters: id={}", id, id);
        RankedSeasonResponse response = rankedSeasonService.startSeason(id);
        log.info("Call to API: POST /api/v1/ranked-seasons/{}/start completed", id);
        return response;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an upcoming ranked season",
            description = "Spec 069: with its cashprize settings and its deleted donations. `409 SEASON_NOT_UPCOMING` "
                    + "for a season already started, `409 CASHPRIZE_HAS_DONATIONS` while it has a donation.")
    public void deleteSeason(@PathVariable Long id) {
        log.info("Call to API: DELETE /api/v1/ranked-seasons/{} with parameters: id={}", id, id);
        rankedSeasonService.deleteSeason(id);
        log.info("Call to API: DELETE /api/v1/ranked-seasons/{} completed", id);
    }

    @GetMapping(value = "/{id}/matches/export", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Export a season",
            description = "Its matches with their teams and players (each with the Elo of the match and the stats "
                    + "sent for them) and the Elo of every player rated in it (spec 054), as an attachment. `404` for "
                    + "an unknown season.")
    public ResponseEntity<SeasonExportResponse> exportSeasonMatches(@PathVariable Long id) {
        log.info("Call to API: GET /api/v1/ranked-seasons/{}/matches/export with parameters: id={}", id, id);
        SeasonExport export = seasonExportService.export(id);
        log.info("Call to API: GET /api/v1/ranked-seasons/{}/matches/export completed: matches={}",
                id, export.body().matches().size());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(export.fileName()).build().toString())
                .body(export.body());
    }
}
