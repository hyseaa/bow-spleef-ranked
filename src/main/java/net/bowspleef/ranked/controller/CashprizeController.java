package net.bowspleef.ranked.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.bowspleef.ranked.dto.CashprizeActorRequest;
import net.bowspleef.ranked.dto.CashprizeDonationCorrection;
import net.bowspleef.ranked.dto.CashprizeDonationRequest;
import net.bowspleef.ranked.dto.CashprizeDonationResponse;
import net.bowspleef.ranked.dto.CashprizeEligibilityRequest;
import net.bowspleef.ranked.dto.CashprizeFundingShareRequest;
import net.bowspleef.ranked.dto.CashprizeLinkRequest;
import net.bowspleef.ranked.dto.CashprizeLinkResponse;
import net.bowspleef.ranked.dto.CashprizePositionResponse;
import net.bowspleef.ranked.dto.CashprizeResponse;
import net.bowspleef.ranked.dto.CashprizeSplitRequest;
import net.bowspleef.ranked.dto.CashprizeSummaryResponse;
import net.bowspleef.ranked.dto.PageResponse;
import net.bowspleef.ranked.service.CashprizeService;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The community cashprize of the seasons (spec 048, ADR-0055): a ledger kept by hand, no money in the system.
 * Amounts in cents, percentages in basis points (1 % = 100). The writes carry the Discord id of the cashprize
 * admin, checked by the bot and stored here.
 */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Cashprize", description = "The community cashprize of the seasons, kept by hand (spec 048)")
public class CashprizeController {

    private final CashprizeService cashprizeService;

    @GetMapping("/cashprizes")
    @Operation(summary = "List the seasons eligible for a cashprize",
            description = "Newest first; `open` when donations can still be recorded (REQ-048-01, REQ-048-11).")
    public List<CashprizeResponse> getEligible() {
        log.info("Call to API: GET /api/v1/cashprizes");
        return cashprizeService.getEligible();
    }

    @GetMapping("/cashprizes/{seasonId}")
    @Operation(summary = "The figures of a season's cashprize",
            description = "Total, funding (its share and whatever no player receives), prize pool, prizes, and each position of the split with "
                    + "its amount and player: today's holder while the season runs, the frozen one after "
                    + "(REQ-048-06, REQ-048-13). `404 CASHPRIZE_NOT_FOUND` for a season not eligible.")
    public CashprizeSummaryResponse getSummary(@PathVariable Long seasonId) {
        log.info("Call to API: GET /api/v1/cashprizes/{}", seasonId);
        return cashprizeService.getSummary(seasonId);
    }

    @PutMapping("/cashprizes/{seasonId}/eligibility")
    @Operation(summary = "Mark a season eligible for a cashprize or not",
            description = "Created on first use with a 10 % funding share and the default split (REQ-048-01, "
                    + "REQ-048-09, REQ-048-19); `409 SEASON_NOT_ACTIVE` for an ended season.")
    public CashprizeResponse setEligibility(@PathVariable Long seasonId,
                                            @Valid @RequestBody CashprizeEligibilityRequest request) {
        log.info("Call to API: PUT /api/v1/cashprizes/{}/eligibility with parameters: request={}", seasonId, request);
        return cashprizeService.setEligible(seasonId, request.eligible(), request.actorDiscordId());
    }

    @PutMapping("/cashprizes/{seasonId}/funding-share")
    @Operation(summary = "Set the funding share of a season's cashprize",
            description = "In basis points, 0 to 10000, before the first donation only (REQ-048-16, REQ-048-19).")
    public CashprizeResponse setFundingShare(@PathVariable Long seasonId,
                                             @Valid @RequestBody CashprizeFundingShareRequest request) {
        log.info("Call to API: PUT /api/v1/cashprizes/{}/funding-share with parameters: request={}", seasonId, request);
        return cashprizeService.setFundingShare(seasonId, request.fundingShareBp(), request.actorDiscordId());
    }

    @PutMapping("/cashprizes/{seasonId}/split")
    @Operation(summary = "Set the split of a season's cashprize",
            description = "The share of each position from the top, in basis points, 1 to 10 positions, 100 % at "
                    + "most, before the first donation only (REQ-048-08, REQ-048-16).")
    public CashprizeResponse setSplit(@PathVariable Long seasonId, @Valid @RequestBody CashprizeSplitRequest request) {
        log.info("Call to API: PUT /api/v1/cashprizes/{}/split with parameters: request={}", seasonId, request);
        return cashprizeService.setSplit(seasonId, request.sharesBp(), request.actorDiscordId());
    }

    @GetMapping("/cashprizes/{seasonId}/donations")
    @Operation(summary = "The donations of a season's cashprize, newest first (REQ-048-07)")
    public PageResponse<CashprizeDonationResponse> getDonations(
            @PathVariable Long seasonId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        log.info("Call to API: GET /api/v1/cashprizes/{}/donations with parameters: page={}, size={}", seasonId, page, size);
        return cashprizeService.getDonations(seasonId, page, size);
    }

    @PostMapping("/cashprizes/{seasonId}/donations")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record a donation the cashprize admin received",
            description = "Amount in cents; `donorDiscordId` for a member, none for a typed name (REQ-048-04, "
                    + "REQ-048-14). `409 CASHPRIZE_CLOSED` once the season ended (REQ-048-18).")
    public CashprizeDonationResponse recordDonation(@PathVariable Long seasonId,
                                                    @Valid @RequestBody CashprizeDonationRequest request) {
        log.info("Call to API: POST /api/v1/cashprizes/{}/donations with parameters: cents={}, actor={}",
                seasonId, request.amountCents(), request.actorDiscordId());
        return cashprizeService.recordDonation(seasonId, request);
    }

    @PatchMapping("/cashprize-donations/{id}")
    @Operation(summary = "Correct a donation",
            description = "The fields given replace the old ones; the donation before and after is kept "
                    + "(REQ-048-12, REQ-048-17).")
    public CashprizeDonationResponse correctDonation(@PathVariable Long id,
                                                     @Valid @RequestBody CashprizeDonationCorrection correction) {
        log.info("Call to API: PATCH /api/v1/cashprize-donations/{} with parameters: actor={}", id,
                correction.actorDiscordId());
        return cashprizeService.correctDonation(id, correction);
    }

    @DeleteMapping("/cashprize-donations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a donation",
            description = "Kept in the history, out of the total (REQ-048-12, REQ-048-17).")
    public void deleteDonation(@PathVariable Long id,
                               @RequestParam @NotBlank @Pattern(regexp = "^\\d{1,32}$") String actorDiscordId) {
        log.info("Call to API: DELETE /api/v1/cashprize-donations/{} with parameters: actor={}", id, actorDiscordId);
        cashprizeService.deleteDonation(id, actorDiscordId);
    }

    @PostMapping("/cashprizes/{seasonId}/prizes/{position}/paid")
    @Operation(summary = "Mark a frozen prize paid",
            description = "The maintainer paid it by hand; the system never sends money (REQ-048-13). "
                    + "`404 PRIZE_NOT_FOUND` while the season runs or for a position with no player.")
    public CashprizePositionResponse markPaid(@PathVariable Long seasonId, @PathVariable @Min(1) @Max(10) int position,
                                              @Valid @RequestBody CashprizeActorRequest request) {
        log.info("Call to API: POST /api/v1/cashprizes/{}/prizes/{}/paid with parameters: actor={}",
                seasonId, position, request.actorDiscordId());
        return cashprizeService.markPaid(seasonId, position, request.actorDiscordId());
    }

    @GetMapping("/cashprize-link")
    @Operation(summary = "The donation link shown by /hy-cashprize donate (null when not set)")
    public CashprizeLinkResponse getLink() {
        log.info("Call to API: GET /api/v1/cashprize-link");
        return new CashprizeLinkResponse(cashprizeService.getDonationLink());
    }

    @PutMapping("/cashprize-link")
    @Operation(summary = "Set the donation link",
            description = "An https URL; null or blank closes the donations (REQ-048-03).")
    public CashprizeLinkResponse setLink(@Valid @RequestBody CashprizeLinkRequest request) {
        log.info("Call to API: PUT /api/v1/cashprize-link with parameters: request={}", request);
        return new CashprizeLinkResponse(cashprizeService.setDonationLink(request.link(), request.actorDiscordId()));
    }
}
