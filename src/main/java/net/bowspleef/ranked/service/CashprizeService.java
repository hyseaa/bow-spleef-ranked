package net.bowspleef.ranked.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.bowspleef.ranked.dto.CashprizeDonationCorrection;
import net.bowspleef.ranked.dto.CashprizeDonationRequest;
import net.bowspleef.ranked.dto.CashprizeDonationResponse;
import net.bowspleef.ranked.dto.CashprizePositionResponse;
import net.bowspleef.ranked.dto.CashprizeResponse;
import net.bowspleef.ranked.dto.CashprizeSummaryResponse;
import net.bowspleef.ranked.dto.LeaderboardRow;
import net.bowspleef.ranked.dto.PageResponse;
import net.bowspleef.ranked.exception.CashprizeClosedException;
import net.bowspleef.ranked.exception.CashprizeHasDonationsException;
import net.bowspleef.ranked.exception.CashprizeNotFoundException;
import net.bowspleef.ranked.exception.DonationNotFoundException;
import net.bowspleef.ranked.exception.InvalidDonationLinkException;
import net.bowspleef.ranked.exception.PrizeNotFoundException;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
import net.bowspleef.ranked.exception.SeasonNotActiveException;
import net.bowspleef.ranked.mapper.CashprizeDonationMapper;
import net.bowspleef.ranked.mapper.CashprizeMapper;
import net.bowspleef.ranked.mapper.CashprizePrizeMapper;
import net.bowspleef.ranked.mapper.EloMapper;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.model.Cashprize;
import net.bowspleef.ranked.model.CashprizeDonation;
import net.bowspleef.ranked.model.CashprizeDonationChange;
import net.bowspleef.ranked.model.CashprizePrize;
import net.bowspleef.ranked.model.RankedSeason;
import net.bowspleef.ranked.model.SeasonStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The community cashprize of the seasons, kept as a ledger by hand (spec 048, ADR-0055): which seasons are eligible,
 * their funding share and split, the donation link. The system never handles money. Every write carries the Discord
 * id of the cashprize admin, checked by the bot and stored here.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CashprizeService {

    static final int MAX_LINK_LENGTH = 500;

    private final CashprizeMapper cashprizeMapper;
    private final CashprizeDonationMapper donationMapper;
    private final RankedSeasonMapper rankedSeasonMapper;
    private final ObjectMapper objectMapper;
    private final CashprizePrizeMapper prizeMapper;
    private final EloMapper eloMapper;
    private final EloRecomputeService eloRecomputeService;
    private final UsernameCache usernameCache;

    /** REQ-048-01, REQ-048-09, REQ-048-19: created on first use with the default funding share and split. */
    @Transactional
    public CashprizeResponse setEligible(Long seasonId, boolean eligible, String actorDiscordId) {
        log.info("Setting cashprize eligibility: seasonId={}, eligible={}, actor={}", seasonId, eligible, actorDiscordId);
        RankedSeason season = season(seasonId);
        if (cashprizeMapper.lockBySeasonId(seasonId).isPresent()) {
            cashprizeMapper.updateEligible(seasonId, eligible, actorDiscordId);
        } else {
            if (!eligible) {
                throw new CashprizeNotFoundException("Season " + seasonId + " has no cashprize");
            }
            if (season.status() == SeasonStatus.ENDED) {
                throw new SeasonNotActiveException("Season " + seasonId + " has ended: it cannot be made eligible");
            }
            Cashprize cashprize = new Cashprize();
            cashprize.setRankedSeasonId(seasonId);
            cashprize.setEligible(true);
            cashprize.setFundingShareBp(CashprizeMath.DEFAULT_FUNDING_SHARE_BP);
            cashprize.setUpdatedByDiscordId(actorDiscordId);
            cashprizeMapper.insert(cashprize);
            writeSplit(seasonId, CashprizeMath.DEFAULT_SPLIT_BP);
        }
        log.info("Cashprize eligibility set: seasonId={}, eligible={}", seasonId, eligible);
        return toResponse(cashprizeMapper.findBySeasonId(seasonId).orElseThrow(), season);
    }

    /** REQ-048-08, REQ-048-16, REQ-048-19. */
    @Transactional
    public CashprizeResponse setFundingShare(Long seasonId, int fundingShareBp, String actorDiscordId) {
        log.info("Setting cashprize funding share: seasonId={}, bp={}, actor={}", seasonId, fundingShareBp, actorDiscordId);
        CashprizeMath.validateFundingShare(fundingShareBp);
        lockEditable(seasonId);
        cashprizeMapper.updateFundingShare(seasonId, fundingShareBp, actorDiscordId);
        return getCashprize(seasonId);
    }

    /** REQ-048-08, REQ-048-16. */
    @Transactional
    public CashprizeResponse setSplit(Long seasonId, List<Integer> sharesBp, String actorDiscordId) {
        log.info("Setting cashprize split: seasonId={}, split={}, actor={}", seasonId, sharesBp, actorDiscordId);
        CashprizeMath.validateSplit(sharesBp);
        lockEditable(seasonId);
        writeSplit(seasonId, sharesBp);
        return getCashprize(seasonId);
    }

    /** REQ-048-01, REQ-048-11: the eligible seasons, newest first. */
    @Transactional(readOnly = true)
    public List<CashprizeResponse> getEligible() {
        return cashprizeMapper.findEligible().stream()
                .map(c -> toResponse(c, season(c.getRankedSeasonId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public CashprizeResponse getCashprize(Long seasonId) {
        return toResponse(eligibleCashprize(seasonId), season(seasonId));
    }

    @Transactional(readOnly = true)
    public String getDonationLink() {
        return cashprizeMapper.findDonationLink();
    }

    /** REQ-048-03: an https URL, or null (or blank) to close the donations. */
    @Transactional
    public String setDonationLink(String link, String actorDiscordId) {
        String value = link == null || link.isBlank() ? null : link.strip();
        if (value != null) {
            validateLink(value);
        }
        log.info("Setting the cashprize donation link: link={}, actor={}", value, actorDiscordId);
        cashprizeMapper.updateDonationLink(value, actorDiscordId);
        return value;
    }

    static void validateLink(String link) {
        if (link.length() > MAX_LINK_LENGTH) {
            throw new InvalidDonationLinkException("A donation link is " + MAX_LINK_LENGTH + " characters at most");
        }
        try {
            URI uri = new URI(link);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getHost().isBlank()) {
                throw new InvalidDonationLinkException("A donation link is an https URL, got " + link);
            }
        } catch (URISyntaxException e) {
            throw new InvalidDonationLinkException("A donation link is an https URL, got " + link);
        }
    }

    /**
     * REQ-048-10: called in the deactivation of a season, after it was made inactive. An eligible cashprize not yet
     * frozen gets its total, its funding share's amount and one prize per position of the split that has a player,
     * in the Elo leaderboard's order ({@code /hy-leaderboard}); a season whose Elo is stale is recomputed first.
     */
    @Transactional
    public void freezeIfEligible(Long seasonId) {
        Optional<Cashprize> locked = cashprizeMapper.lockBySeasonId(seasonId);
        if (locked.isEmpty() || !locked.get().isEligible() || locked.get().getFrozenAt() != null) {
            return;
        }
        Cashprize cashprize = locked.get();
        if (season(seasonId).isEloDirty()) {
            log.info("Recomputing season {} before freezing its cashprize", seasonId);
            eloRecomputeService.recomputeSeasonElo(seasonId);
        }
        long total = donationMapper.totalBySeason(seasonId);
        List<Integer> split = cashprizeMapper.findSplit(seasonId);
        List<LeaderboardRow> top = eloMapper.findLeaderboard(seasonId, split.size(), 0);
        CashprizeMath.Breakdown breakdown = CashprizeMath.breakdown(total, cashprize.getFundingShareBp(), split, top.size());
        for (int i = 0; i < top.size(); i++) {
            CashprizePrize prize = new CashprizePrize();
            prize.setRankedSeasonId(seasonId);
            prize.setPosition(i + 1);
            prize.setPlayerUuid(top.get(i).getUuid());
            prize.setShareBp(split.get(i));
            prize.setAmountCents(breakdown.shareCents().get(i));
            prizeMapper.insert(prize);
        }
        cashprizeMapper.freeze(seasonId, total, breakdown.fundingCents());
        log.info("Cashprize frozen: seasonId={}, totalCents={}, fundingCents={}, prizes={}",
                seasonId, total, breakdown.fundingCents(), top.size());
    }

    /**
     * REQ-048-06, REQ-048-13: the figures of an eligible season and each position of its split, with today's
     * holder while it runs, the frozen player and whether paid once it ended.
     */
    @Transactional(readOnly = true)
    public CashprizeSummaryResponse getSummary(Long seasonId) {
        Cashprize cashprize = eligibleCashprize(seasonId);
        RankedSeason season = season(seasonId);
        List<Integer> split = cashprizeMapper.findSplit(seasonId);
        List<CashprizePositionResponse> positions = new ArrayList<>();
        CashprizeMath.Breakdown breakdown;
        if (cashprize.getFrozenAt() != null) {
            List<CashprizePrize> prizes = prizeMapper.findBySeason(seasonId);
            breakdown = CashprizeMath.breakdown(cashprize.getTotalCents(), cashprize.getFundingShareBp(), split,
                    prizes.size());
            for (int i = 0; i < split.size(); i++) {
                CashprizePrize prize = i < prizes.size() ? prizes.get(i) : null;
                positions.add(position(i, split, breakdown, prize == null ? null : prize.getPlayerUuid(),
                        prize == null ? null : prize.getPaidAt()));
            }
        } else {
            List<LeaderboardRow> top = eloMapper.findLeaderboard(seasonId, split.size(), 0);
            // REQ-069-07: an upcoming season has no player yet; each position shows what it will receive
            int filled = season.status() == SeasonStatus.UPCOMING ? split.size() : top.size();
            breakdown = CashprizeMath.breakdown(donationMapper.totalBySeason(seasonId), cashprize.getFundingShareBp(),
                    split, filled);
            for (int i = 0; i < split.size(); i++) {
                positions.add(position(i, split, breakdown, i < top.size() ? top.get(i).getUuid() : null, null));
            }
        }
        return new CashprizeSummaryResponse(seasonId, season.getName(), isOpen(cashprize, season),
                cashprize.getFrozenAt(), breakdown.totalCents(), cashprize.getFundingShareBp(),
                breakdown.fundingCents(), breakdown.poolCents(), breakdown.prizesCents(), positions,
                season.status(), season.getPlannedStartsAt());
    }

    /** REQ-048-13: a frozen prize marked paid, once; the system never sends the money. */
    @Transactional
    public CashprizePositionResponse markPaid(Long seasonId, int position, String actorDiscordId) {
        log.info("Marking a cashprize prize paid: seasonId={}, position={}, actor={}", seasonId, position, actorDiscordId);
        eligibleCashprize(seasonId);
        if (prizeMapper.markPaid(seasonId, position, actorDiscordId) == 0) {
            throw new PrizeNotFoundException("Season " + seasonId + " has no frozen prize at position " + position);
        }
        CashprizePrize prize = prizeMapper.findBySeason(seasonId).stream()
                .filter(p -> p.getPosition() == position)
                .findFirst()
                .orElseThrow();
        return new CashprizePositionResponse(position, prize.getShareBp(), prize.getAmountCents(),
                prize.getPlayerUuid(), usernameCache.get(prize.getPlayerUuid()), prize.getPaidAt());
    }

    private CashprizePositionResponse position(int index, List<Integer> split, CashprizeMath.Breakdown breakdown,
                                               UUID player, OffsetDateTime paidAt) {
        return new CashprizePositionResponse(index + 1, split.get(index), breakdown.shareCents().get(index), player,
                player == null ? null : usernameCache.get(player), paidAt);
    }

    /** REQ-048-04, REQ-048-14, REQ-048-18: a donation the cashprize admin received, under the cashprize's lock. */
    @Transactional
    public CashprizeDonationResponse recordDonation(Long seasonId, CashprizeDonationRequest request) {
        log.info("Recording a cashprize donation: seasonId={}, cents={}, member={}, anonymous={}, actor={}",
                seasonId, request.amountCents(), request.donorDiscordId() != null, request.anonymous(),
                request.actorDiscordId());
        lockOpen(seasonId);
        CashprizeDonation donation = new CashprizeDonation();
        donation.setRankedSeasonId(seasonId);
        donation.setDonorDiscordId(blankToNull(request.donorDiscordId()));
        donation.setDonorName(request.donorName().strip());
        donation.setAmountCents(request.amountCents());
        donation.setAnonymous(request.anonymous());
        donation.setRecordedByDiscordId(request.actorDiscordId());
        donationMapper.insert(donation);
        log.info("Cashprize donation recorded: id={}, seasonId={}", donation.getId(), seasonId);
        return toResponse(donation);
    }

    /** REQ-048-12, REQ-048-17: each field left null is kept; the donation before and after is kept. */
    @Transactional
    public CashprizeDonationResponse correctDonation(Long donationId, CashprizeDonationCorrection correction) {
        log.info("Correcting cashprize donation: id={}, actor={}", donationId, correction.actorDiscordId());
        CashprizeDonation donation = activeDonation(donationId);
        lockOpen(donation.getRankedSeasonId());
        donation = activeDonation(donationId);
        String before = snapshot(donation);
        if (correction.donorName() != null) {
            donation.setDonorName(correction.donorName().strip());
            donation.setDonorDiscordId(blankToNull(correction.donorDiscordId()));
        }
        if (correction.amountCents() != null) {
            donation.setAmountCents(correction.amountCents());
        }
        if (correction.anonymous() != null) {
            donation.setAnonymous(correction.anonymous());
        }
        donationMapper.update(donation);
        donationMapper.insertChange(change(donationId, CashprizeDonationChange.CORRECTED, before, snapshot(donation),
                correction.actorDiscordId()));
        return toResponse(donation);
    }

    /** REQ-048-12, REQ-048-17: a soft deletion, kept with the donation as it was. */
    @Transactional
    public void deleteDonation(Long donationId, String actorDiscordId) {
        log.info("Deleting cashprize donation: id={}, actor={}", donationId, actorDiscordId);
        CashprizeDonation donation = activeDonation(donationId);
        lockOpen(donation.getRankedSeasonId());
        donation = activeDonation(donationId);
        donationMapper.softDelete(donationId);
        donationMapper.insertChange(change(donationId, CashprizeDonationChange.DELETED, snapshot(donation), null,
                actorDiscordId));
    }

    /** REQ-048-07: the donations of an eligible season, newest first. */
    @Transactional(readOnly = true)
    public PageResponse<CashprizeDonationResponse> getDonations(Long seasonId, int page, int size) {
        eligibleCashprize(seasonId);
        long total = donationMapper.countBySeason(seasonId);
        List<CashprizeDonationResponse> content = donationMapper.findBySeason(seasonId, size, page * size).stream()
                .map(CashprizeService::toResponse)
                .toList();
        return PageResponse.of(content, page, size, total);
    }

    private CashprizeDonation activeDonation(Long donationId) {
        return donationMapper.findActiveById(donationId)
                .orElseThrow(() -> new DonationNotFoundException("No donation " + donationId));
    }

    /** Locks an eligible cashprize open to donations (REQ-048-18). */
    private Cashprize lockOpen(Long seasonId) {
        Cashprize cashprize = cashprizeMapper.lockBySeasonId(seasonId)
                .filter(Cashprize::isEligible)
                .orElseThrow(() -> new CashprizeNotFoundException("Season " + seasonId + " is not eligible for a cashprize"));
        if (!isOpen(cashprize, season(seasonId))) {
            throw new CashprizeClosedException("The donations of season " + seasonId + " are closed");
        }
        return cashprize;
    }

    private String snapshot(CashprizeDonation donation) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("donorDiscordId", donation.getDonorDiscordId());
        fields.put("donorName", donation.getDonorName());
        fields.put("amountCents", donation.getAmountCents());
        fields.put("anonymous", donation.isAnonymous());
        try {
            return objectMapper.writeValueAsString(fields);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot write a donation as JSON", e);
        }
    }

    private static CashprizeDonationChange change(Long donationId, String action, String before, String after,
                                                  String actorDiscordId) {
        CashprizeDonationChange change = new CashprizeDonationChange();
        change.setDonationId(donationId);
        change.setAction(action);
        change.setBeforeJson(before);
        change.setAfterJson(after);
        change.setChangedByDiscordId(actorDiscordId);
        return change;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static CashprizeDonationResponse toResponse(CashprizeDonation d) {
        return new CashprizeDonationResponse(d.getId(), d.getRankedSeasonId(), d.getDonorDiscordId(), d.getDonorName(),
                d.isAnonymous(), d.getAmountCents(), d.getRecordedAt());
    }

    /** The cashprize of an eligible season, or {@code CASHPRIZE_NOT_FOUND}. */
    Cashprize eligibleCashprize(Long seasonId) {
        return cashprizeMapper.findBySeasonId(seasonId)
                .filter(Cashprize::isEligible)
                .orElseThrow(() -> new CashprizeNotFoundException("Season " + seasonId + " is not eligible for a cashprize"));
    }

    /** Locks an eligible cashprize whose split and funding share may still change (REQ-048-16). */
    private Cashprize lockEditable(Long seasonId) {
        Cashprize cashprize = cashprizeMapper.lockBySeasonId(seasonId)
                .filter(Cashprize::isEligible)
                .orElseThrow(() -> new CashprizeNotFoundException("Season " + seasonId + " is not eligible for a cashprize"));
        if (donationMapper.countBySeason(seasonId) > 0) {
            throw new CashprizeHasDonationsException("Season " + seasonId
                    + " already has donations: its split and funding share no longer change");
        }
        return cashprize;
    }

    private void writeSplit(Long seasonId, List<Integer> sharesBp) {
        cashprizeMapper.deleteSplit(seasonId);
        for (int i = 0; i < sharesBp.size(); i++) {
            cashprizeMapper.insertSplitShare(seasonId, i + 1, sharesBp.get(i));
        }
    }

    RankedSeason season(Long seasonId) {
        return rankedSeasonMapper.findById(seasonId).orElseThrow(() -> new RankedSeasonNotFoundException(seasonId));
    }

    /**
     * REQ-048-18, REQ-069-06: donations are recorded only while the season has not ended (upcoming or active) and its
     * cashprize is not frozen.
     */
    static boolean isOpen(Cashprize cashprize, RankedSeason season) {
        return cashprize.isEligible() && season.status() != SeasonStatus.ENDED && cashprize.getFrozenAt() == null;
    }

    /**
     * Spec 069, REQ-069-11: the cashprize of an upcoming season deleted before the season, with its deleted donations
     * and their history (the maintainer's choice, spec 069 Q7); refused while a donation is not deleted.
     */
    @Transactional
    public void deleteForSeason(Long seasonId) {
        if (cashprizeMapper.lockBySeasonId(seasonId).isEmpty()) {
            return;
        }
        if (donationMapper.countBySeason(seasonId) > 0) {
            throw new CashprizeHasDonationsException("Season " + seasonId
                    + " has donations: delete them before the season");
        }
        donationMapper.deleteChangesBySeason(seasonId);
        donationMapper.deleteAllBySeason(seasonId);
        cashprizeMapper.deleteSplit(seasonId);
        cashprizeMapper.delete(seasonId);
        log.info("Cashprize deleted with its upcoming season: seasonId={}", seasonId);
    }

    private CashprizeResponse toResponse(Cashprize cashprize, RankedSeason season) {
        Long seasonId = cashprize.getRankedSeasonId();
        return new CashprizeResponse(seasonId, season.getName(), season.getGameType(), cashprize.isEligible(),
                isOpen(cashprize, season), cashprize.getFundingShareBp(), cashprizeMapper.findSplit(seasonId),
                donationMapper.totalBySeason(seasonId), donationMapper.countBySeason(seasonId), season.status(),
                season.getPlannedStartsAt());
    }
}
