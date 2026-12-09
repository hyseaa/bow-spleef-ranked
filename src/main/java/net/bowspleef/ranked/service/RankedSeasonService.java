package net.bowspleef.ranked.service;

import net.bowspleef.ranked.client.MatchWebhookClient;
import net.bowspleef.ranked.dto.RankedSeasonRequest;
import net.bowspleef.ranked.dto.RankedSeasonResponse;
import net.bowspleef.ranked.dto.SeasonDeactivatedPayload;
import net.bowspleef.ranked.exception.ActiveSeasonAlreadyExistsException;
import net.bowspleef.ranked.exception.RankedSeasonNotFoundException;
import net.bowspleef.ranked.exception.SeasonNotActiveException;
import net.bowspleef.ranked.exception.SeasonNotUpcomingException;
import net.bowspleef.ranked.exception.UpcomingSeasonAlreadyExistsException;
import net.bowspleef.ranked.model.SeasonStatus;
import org.springframework.dao.DuplicateKeyException;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.model.RankedSeason;
import net.bowspleef.ranked.model.RatingAlgorithm;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class RankedSeasonService {

    private final RankedSeasonMapper rankedSeasonMapper;
    private final MatchWebhookClient matchWebhookClient;
    private final CashprizeService cashprizeService;

    @Transactional
    public RankedSeasonResponse createSeason(RankedSeasonRequest request) {
        log.info("Creating ranked season: name={}, gameType={}, upcoming={}", request.name(), request.gameType(),
                request.upcoming());
        if (request.upcoming()) {
            return createUpcoming(request);
        }
        if (rankedSeasonMapper.findActiveByGameType(request.gameType()).isPresent()) {
            log.warn("Cannot create season: active season already exists for gameType={}", request.gameType());
            throw new ActiveSeasonAlreadyExistsException(request.gameType());
        }

        RankedSeason season = new RankedSeason();
        season.setName(request.name());
        season.setStartsAt(OffsetDateTime.now());
        season.setGameType(request.gameType());
        season.setActive(true);
        season.setRatingAlgorithm(RatingAlgorithm.OPENSKILL_GAMES);
        rankedSeasonMapper.insert(season);
        log.info("Ranked season created: id={}, name={}, gameType={}", season.getId(), season.getName(), season.getGameType());
        return toResponse(season);
    }

    /** Spec 069, REQ-069-01, REQ-069-09, REQ-069-10: not active, no start date, at most one per game type. */
    private RankedSeasonResponse createUpcoming(RankedSeasonRequest request) {
        if (rankedSeasonMapper.findUpcomingByGameType(request.gameType()).isPresent()) {
            throw new UpcomingSeasonAlreadyExistsException(request.gameType());
        }
        RankedSeason season = new RankedSeason();
        season.setName(request.name());
        season.setGameType(request.gameType());
        season.setActive(false);
        season.setPlannedStartsAt(request.plannedStartsAt());
        season.setRatingAlgorithm(RatingAlgorithm.OPENSKILL_GAMES);
        try {
            rankedSeasonMapper.insert(season);
        } catch (DuplicateKeyException e) {
            throw new UpcomingSeasonAlreadyExistsException(request.gameType());
        }
        log.info("Upcoming ranked season created: id={}, name={}, gameType={}", season.getId(), season.getName(),
                season.getGameType());
        return toResponse(season);
    }

    /** Spec 069, REQ-069-03: an upcoming season made active now, refused while its game type has an active one. */
    @Transactional
    public RankedSeasonResponse startSeason(Long id) {
        log.info("Starting ranked season: id={}", id);
        RankedSeason season = rankedSeasonMapper.findById(id).orElseThrow(() -> new RankedSeasonNotFoundException(id));
        if (season.status() != SeasonStatus.UPCOMING) {
            throw new SeasonNotUpcomingException(id);
        }
        if (rankedSeasonMapper.findActiveByGameType(season.getGameType()).isPresent()) {
            throw new ActiveSeasonAlreadyExistsException(season.getGameType());
        }
        try {
            if (rankedSeasonMapper.start(id) == 0) {
                throw new SeasonNotUpcomingException(id);
            }
        } catch (DuplicateKeyException e) {
            // another season of the game type became active meanwhile (one active season per game type, V13)
            throw new ActiveSeasonAlreadyExistsException(season.getGameType());
        }
        log.info("Ranked season started: id={}", id);
        return rankedSeasonMapper.findById(id).map(this::toResponse).orElseThrow();
    }

    /** Spec 069, REQ-069-11: an upcoming season deleted with its cashprize, refused while it has a donation. */
    @Transactional
    public void deleteSeason(Long id) {
        log.info("Deleting ranked season: id={}", id);
        RankedSeason season = rankedSeasonMapper.findById(id).orElseThrow(() -> new RankedSeasonNotFoundException(id));
        if (season.status() != SeasonStatus.UPCOMING) {
            throw new SeasonNotUpcomingException(id);
        }
        cashprizeService.deleteForSeason(id);
        if (rankedSeasonMapper.deleteUpcoming(id) == 0) {
            throw new SeasonNotUpcomingException(id);
        }
        log.info("Upcoming ranked season deleted: id={}", id);
    }

    @Transactional
    public RankedSeasonResponse deactivateSeason(Long id) {
        log.info("Deactivating ranked season: id={}", id);
        // Read first: the bot is told only when the season really was active (spec 005). A repeated deactivation
        // must not make it remove the roles of a newer season of the same game type.
        RankedSeason before = rankedSeasonMapper.findById(id).orElseThrow(() -> {
            log.warn("Cannot deactivate season: not found for id={}", id);
            return new RankedSeasonNotFoundException(id);
        });
        if (before.status() == SeasonStatus.UPCOMING) {
            // spec 069: an upcoming season is deleted, never ended
            throw new SeasonNotActiveException("Season " + id + " has not started: it cannot be deactivated");
        }
        if (rankedSeasonMapper.deactivate(id) == 0) {
            log.warn("Cannot deactivate season: not found for id={}", id);
            throw new RankedSeasonNotFoundException(id);
        }
        RankedSeasonResponse response = rankedSeasonMapper.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new RankedSeasonNotFoundException(id));
        log.info("Ranked season deactivated: id={}", id);
        if (before.isActive()) {
            // Spec 048, REQ-048-10: an eligible cashprize is frozen in the same transaction.
            cashprizeService.freezeIfEligible(id);
            matchWebhookClient.notifySeasonDeactivated(new SeasonDeactivatedPayload(id, before.getGameType()));
        }
        return response;
    }

    @Transactional(readOnly = true)
    public RankedSeasonResponse getSeason(Long id) {
        log.debug("Fetching ranked season: id={}", id);
        return rankedSeasonMapper.findById(id)
                .map(s -> {
                    log.debug("Found ranked season: id={}, name={}", id, s.getName());
                    return toResponse(s);
                })
                .orElseThrow(() -> {
                    log.warn("Ranked season not found: id={}", id);
                    return new RankedSeasonNotFoundException(id);
                });
    }

    @Transactional(readOnly = true)
    public List<RankedSeasonResponse> getAllSeasons() {
        log.debug("Fetching all ranked seasons");
        List<RankedSeasonResponse> result = rankedSeasonMapper.findAll().stream()
                .map(this::toResponse)
                .toList();
        log.debug("Found {} ranked season(s)", result.size());
        return result;
    }

    private RankedSeasonResponse toResponse(RankedSeason season) {
        return new RankedSeasonResponse(
                season.getId(),
                season.getName(),
                season.getStartsAt(),
                season.getEndsAt(),
                season.getGameType(),
                season.isActive(),
                season.getRatingAlgorithm(),
                season.status(),
                season.getPlannedStartsAt()
        );
    }
}
