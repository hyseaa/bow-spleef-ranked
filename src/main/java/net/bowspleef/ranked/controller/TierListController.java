package net.bowspleef.ranked.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import net.bowspleef.ranked.dto.TierListRequest;
import net.bowspleef.ranked.dto.TierListResponse;
import net.bowspleef.ranked.service.TierListService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The tier lists posted from the bot's Activity, each under a short code (spec 056). */
@Slf4j
@RestController
@RequestMapping("/api/v1/tier-lists")
@Tag(name = "Tier lists", description = "The tier lists of the verified players posted from the Activity")
public class TierListController {

    private final TierListService tierListService;

    public TierListController(TierListService tierListService) {
        this.tierListService = tierListService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Keep a tier list under a new code",
            description = "The answer carries the code of 6 characters. `400` (`VALIDATION_FAILED`) for a blank name, "
                    + "a color that is not `#rrggbb`, no Row or more than 12.")
    public TierListResponse create(@Valid @RequestBody TierListRequest request) {
        log.info("Call to API: POST /api/v1/tier-lists with parameters: name={}, author={}, rows={}",
                request.name(), request.authorDiscordId(), request.rows().size());
        TierListResponse response = tierListService.create(request);
        log.info("Call to API: POST /api/v1/tier-lists completed: code={}", response.code());
        return response;
    }

    @GetMapping("/{code}")
    @Operation(summary = "A tier list by its code", description = "`404` (`TIER_LIST_NOT_FOUND`) for an unknown code; "
            + "the code is read without regard to case.")
    public TierListResponse get(@PathVariable String code) {
        log.info("Call to API: GET /api/v1/tier-lists/{} with no parameters", code);
        TierListResponse response = tierListService.get(code);
        log.info("Call to API: GET /api/v1/tier-lists/{} completed", code);
        return response;
    }
}
