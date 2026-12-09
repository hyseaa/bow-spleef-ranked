package net.bowspleef.ranked.service;

import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.client.MatchWebhookClient;
import net.bowspleef.ranked.mapper.GameTypeMapper;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.model.GameType;
import net.bowspleef.ranked.model.RankedSeason;
import net.bowspleef.ranked.model.RatingAlgorithm;
import net.bowspleef.ranked.model.SeasonStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec 069: upcoming seasons in PostgreSQL. */
class UpcomingSeasonIntegrationTest extends AbstractIntegrationTest {

    @MockBean
    private UsernameCache usernameCache;
    @MockBean
    private MatchWebhookClient matchWebhookClient;

    @Autowired
    private GameTypeMapper gameTypeMapper;
    @Autowired
    private RankedSeasonMapper rankedSeasonMapper;

    private String rankedGameType() {
        String name = "up_" + UUID.randomUUID().toString().substring(0, 8);
        GameType gameType = new GameType();
        gameType.setName(name);
        gameType.setDisplayName(name);
        gameType.setRanked(true);
        gameType.setTeamSize(1);
        gameTypeMapper.insert(gameType);
        return name;
    }

    private RankedSeason season(String gameType, boolean active, OffsetDateTime startsAt) {
        RankedSeason season = new RankedSeason();
        season.setName(gameType + (active ? " active" : " upcoming"));
        season.setGameType(gameType);
        season.setActive(active);
        season.setStartsAt(startsAt);
        season.setRatingAlgorithm(RatingAlgorithm.OPENSKILL_GAMES);
        return season;
    }

    @Test
    void anUpcomingSeasonIsStoredWithItsPlannedStartAndReadBack_REQ_069_04() {
        String gameType = rankedGameType();
        RankedSeason upcoming = season(gameType, false, null);
        OffsetDateTime planned = OffsetDateTime.parse("2027-01-15T18:00:00Z");
        upcoming.setPlannedStartsAt(planned);
        rankedSeasonMapper.insert(upcoming);

        RankedSeason read = rankedSeasonMapper.findUpcomingByGameType(gameType).orElseThrow();
        assertThat(read.getId()).isEqualTo(upcoming.getId());
        assertThat(read.getPlannedStartsAt()).isEqualTo(planned);
        assertThat(read.status()).isEqualTo(SeasonStatus.UPCOMING);
        assertThat(rankedSeasonMapper.findActiveByGameType(gameType)).isEmpty();
    }

    @Test
    void theStatusFollowsTheDates_REQ_069_04() {
        String gameType = rankedGameType();
        RankedSeason active = season(gameType, true, OffsetDateTime.now());
        rankedSeasonMapper.insert(active);
        assertThat(rankedSeasonMapper.findById(active.getId()).orElseThrow().status()).isEqualTo(SeasonStatus.ACTIVE);
        rankedSeasonMapper.deactivate(active.getId());
        assertThat(rankedSeasonMapper.findById(active.getId()).orElseThrow().status()).isEqualTo(SeasonStatus.ENDED);
    }

    @Test
    void aSecondUpcomingSeasonOfAGameTypeIsRefused_REQ_069_09() {
        String gameType = rankedGameType();
        rankedSeasonMapper.insert(season(gameType, false, null));
        assertThatThrownBy(() -> rankedSeasonMapper.insert(season(gameType, false, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
        // an upcoming season does not stop an active one of the same game type
        rankedSeasonMapper.insert(season(gameType, true, OffsetDateTime.now()));
        assertThat(rankedSeasonMapper.findActiveByGameType(gameType)).isPresent();
    }

    @Test
    void anActiveSeasonWithoutAStartDateIsRefused_REQ_069_04() {
        String gameType = rankedGameType();
        assertThatThrownBy(() -> rankedSeasonMapper.insert(season(gameType, true, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
