package net.bowspleef.ranked.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import net.bowspleef.ranked.config.MatchStatsSchemas;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * The JSON Schemas of the match stats (spec 067, ADR-0051), open without the API key so that anyone reading a season
 * export can fetch them (REQ-067-06). Static content, outside {@code /api/v1}.
 */
@RestController
@Tag(name = "Schemas", description = "The JSON Schemas of the match stats, one per stats_version (no API key)")
public class SchemaController {

    static final MediaType SCHEMA_JSON = MediaType.parseMediaType("application/schema+json");

    private final MatchStatsSchemas schemas;

    public SchemaController(MatchStatsSchemas schemas) {
        this.schemas = schemas;
    }

    @GetMapping("/schemas/match-stats/{version}.json")
    @SecurityRequirements
    @Operation(summary = "The JSON Schema of a version of the match stats",
            description = "`404` for a version that does not exist. No API key.")
    public ResponseEntity<byte[]> matchStats(@PathVariable String version) {
        if (!version.matches("[1-9]\\d{0,3}")) {
            return ResponseEntity.notFound().build();
        }
        return schemas.file(Integer.parseInt(version))
                .map(bytes -> ResponseEntity.ok().contentType(SCHEMA_JSON).body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
