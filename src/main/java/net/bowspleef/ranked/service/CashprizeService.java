package net.bowspleef.ranked.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.bowspleef.ranked.dto.CashprizeResponse;
import net.bowspleef.ranked.exception.CashprizeHasDonationsException;
import net.bowspleef.ranked.exception.CashprizeNotFoundException;
import net.bowspleef.ranked.exception.InvalidDonationLinkException;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
import net.bowspleef.ranked.exception.SeasonNotActiveException;
import net.bowspleef.ranked.mapper.CashprizeDonationMapper;
import net.bowspleef.ranked.mapper.CashprizeMapper;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.model.Cashprize;
import net.bowspleef.ranked.model.RankedSeason;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

/**
 * The community cashprize of the seasons, kept as a ledger by hand (spec 048, ADR-0055): which seasons are eligible,
 * their hosting share and split, the donation link. The system never handles money. Every write carries the Discord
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

    /** REQ-048-01, REQ-048-09, REQ-048-19: created on first use with the default hosting share and split. */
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
            if (!season.isActive()) {
                throw new SeasonNotActiveException("Season " + seasonId + " has ended: it cannot be made eligible");
            }
            Cashprize cashprize = new Cashprize();
            cashprize.setRankedSeasonId(seasonId);
            cashprize.setEligible(true);
            cashprize.setHostingShareBp(CashprizeMath.DEFAULT_HOSTING_SHARE_BP);
            cashprize.setUpdatedByDiscordId(actorDiscordId);
            cashprizeMapper.insert(cashprize);
            writeSplit(seasonId, CashprizeMath.DEFAULT_SPLIT_BP);
        }
        log.info("Cashprize eligibility set: seasonId={}, eligible={}", seasonId, eligible);
        return toResponse(cashprizeMapper.findBySeasonId(seasonId).orElseThrow(), season);
    }

    /** REQ-048-08, REQ-048-16, REQ-048-19. */
    @Transactional
    public CashprizeResponse setHostingShare(Long seasonId, int hostingShareBp, String actorDiscordId) {
        log.info("Setting cashprize hosting share: seasonId={}, bp={}, actor={}", seasonId, hostingShareBp, actorDiscordId);
        CashprizeMath.validateHostingShare(hostingShareBp);
        lockEditable(seasonId);
        cashprizeMapper.updateHostingShare(seasonId, hostingShareBp, actorDiscordId);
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

    /** The cashprize of an eligible season, or {@code CASHPRIZE_NOT_FOUND}. */
    Cashprize eligibleCashprize(Long seasonId) {
        return cashprizeMapper.findBySeasonId(seasonId)
                .filter(Cashprize::isEligible)
                .orElseThrow(() -> new CashprizeNotFoundException("Season " + seasonId + " is not eligible for a cashprize"));
    }

    /** Locks an eligible cashprize whose split and hosting share may still change (REQ-048-16). */
    private Cashprize lockEditable(Long seasonId) {
        Cashprize cashprize = cashprizeMapper.lockBySeasonId(seasonId)
                .filter(Cashprize::isEligible)
                .orElseThrow(() -> new CashprizeNotFoundException("Season " + seasonId + " is not eligible for a cashprize"));
        if (donationMapper.countBySeason(seasonId) > 0) {
            throw new CashprizeHasDonationsException("Season " + seasonId
                    + " already has donations: its split and hosting share no longer change");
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

    /** REQ-048-18: donations are recorded only while the season runs and its cashprize is not frozen. */
    static boolean isOpen(Cashprize cashprize, RankedSeason season) {
        return cashprize.isEligible() && season.isActive() && cashprize.getFrozenAt() == null;
    }

    private CashprizeResponse toResponse(Cashprize cashprize, RankedSeason season) {
        Long seasonId = cashprize.getRankedSeasonId();
        return new CashprizeResponse(seasonId, season.getName(), season.getGameType(), cashprize.isEligible(),
                isOpen(cashprize, season), cashprize.getHostingShareBp(), cashprizeMapper.findSplit(seasonId),
                donationMapper.totalBySeason(seasonId), donationMapper.countBySeason(seasonId));
    }
}
