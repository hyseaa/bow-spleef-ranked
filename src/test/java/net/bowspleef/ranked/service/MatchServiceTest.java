package net.bowspleef.ranked.service;

import net.bowspleef.ranked.exception.ScoreOutOfRangeException;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.bowspleef.ranked.client.MatchWebhookClient;
import net.bowspleef.ranked.dto.CreateMatchRequest;
import net.bowspleef.ranked.dto.MatchWebhookPayload;
import net.bowspleef.ranked.dto.PlayerEloSnapshot;
import net.bowspleef.ranked.dto.PlayerRankEntry;
import net.bowspleef.ranked.dto.MatchListResponse;
import net.bowspleef.ranked.dto.MatchResponse;
import net.bowspleef.ranked.dto.TeamRequest;
import net.bowspleef.ranked.exception.DuplicatePlayerInMatchException;
import net.bowspleef.ranked.exception.GameTypeNotFoundException;
import net.bowspleef.ranked.exception.IdempotencyKeyReusedException;
import net.bowspleef.ranked.exception.PrivateRankedMatchException;
import net.bowspleef.ranked.exception.InvalidTeamSizeException;
import net.bowspleef.ranked.exception.MatchAlreadyCancelledException;
import net.bowspleef.ranked.exception.MatchCancelWindowExpiredException;
import net.bowspleef.ranked.exception.MatchNotCancellableException;
import net.bowspleef.ranked.exception.MatchNotFoundException;
import net.bowspleef.ranked.mapper.EloMapper;
import net.bowspleef.ranked.mapper.GameTypeMapper;
import net.bowspleef.ranked.mapper.MatchMapper;
import net.bowspleef.ranked.mapper.MatchPlayerStatMapper;
import net.bowspleef.ranked.mapper.PlayerMapper;
import net.bowspleef.ranked.mapper.RankedSeasonMapper;
import net.bowspleef.ranked.mapper.SourceMapper;
import net.bowspleef.ranked.mapper.TeamMapper;
import net.bowspleef.ranked.mapper.TeamPlayerMapper;
import net.bowspleef.ranked.model.GameType;
import net.bowspleef.ranked.model.Match;
import net.bowspleef.ranked.model.Player;
import net.bowspleef.ranked.model.RankedSeason;
import net.bowspleef.ranked.model.Source;
import net.bowspleef.ranked.model.Team;
import net.bowspleef.ranked.model.TeamPlayer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchServiceTest {

    @Mock
    private MatchMapper matchMapper;
    @Mock
    private TeamMapper teamMapper;
    @Mock
    private TeamPlayerMapper teamPlayerMapper;
    @Mock
    private MatchPlayerStatMapper matchPlayerStatMapper;
    @Mock
    private PlayerMapper playerMapper;
    @Mock
    private EloRecomputeService eloRecomputeService;
    @Mock
    private GameTypeMapper gameTypeMapper;
    @Mock
    private RankedSeasonMapper rankedSeasonMapper;
    @Mock
    private SourceMapper sourceMapper;
    @Mock
    private UsernameCache usernameCache;
    @Mock
    private MatchWebhookClient matchWebhookClient;
    @Mock
    private EloMapper eloMapper;
    @Spy
    private ObjectMapper objectMapper;

    @InjectMocks
    private MatchService matchService;

    @Test
    void createMatch_unknownPlayer_isInsertedAutomatically() {
        UUID uuid = UUID.randomUUID();

        doAnswer(inv -> {
            Match m = inv.getArgument(0);
            m.setId(1L);
            m.setPlayedAt(OffsetDateTime.now());
            return null;
        }).when(matchMapper).insert(any(Match.class));
        doAnswer(inv -> {
            Team t = inv.getArgument(0);
            t.setId(1L);
            return null;
        }).when(teamMapper).insert(any(Team.class));
        doAnswer(inv -> {
            TeamPlayer tp = inv.getArgument(0);
            tp.setId(1L);
            return null;
        }).when(teamPlayerMapper).insert(any(TeamPlayer.class));

        Match match = new Match();
        match.setId(1L);
        match.setGameType("BEDWARS");
        match.setSource("DISCORD_BOT");
        match.setPlayedAt(OffsetDateTime.now());
        when(matchMapper.findById(1L)).thenReturn(Optional.of(match));
        when(teamMapper.findByMatchId(1L)).thenReturn(List.of());

        GameType gameType = new GameType();
        gameType.setName("BEDWARS");
        gameType.setDisplayName("Bed Wars");
        gameType.setRanked(false);
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(gameType));

        CreateMatchRequest request = new CreateMatchRequest("BEDWARS", "DISCORD_BOT",
                List.of(new TeamRequest(3, List.of(uuid))), null);

        MatchResponse response = matchService.createMatch(request);

        assertThat(response.gameType()).isEqualTo("BEDWARS");
    }

    @Test
    void createMatch_success_returnsResponse() {
        UUID uuid = UUID.randomUUID();

        doAnswer(inv -> {
            Match m = inv.getArgument(0);
            m.setId(1L);
            m.setPlayedAt(OffsetDateTime.now());
            return null;
        }).when(matchMapper).insert(any(Match.class));
        doAnswer(inv -> {
            Team t = inv.getArgument(0);
            t.setId(1L);
            return null;
        }).when(teamMapper).insert(any(Team.class));
        doAnswer(inv -> {
            TeamPlayer tp = inv.getArgument(0);
            tp.setId(1L);
            return null;
        }).when(teamPlayerMapper).insert(any(TeamPlayer.class));

        Match match = new Match();
        match.setId(1L);
        match.setGameType("BEDWARS");
        match.setSource("DISCORD_BOT");
        match.setPlayedAt(OffsetDateTime.now());
        when(matchMapper.findById(1L)).thenReturn(Optional.of(match));

        Team team = new Team();
        team.setId(1L);
        team.setScore(3);
        when(teamMapper.findByMatchId(1L)).thenReturn(List.of(team));
        TeamPlayer tp = new TeamPlayer();
        tp.setId(1L);
        tp.setTeamId(1L);
        tp.setPlayerUuid(uuid);
        when(teamPlayerMapper.findByTeamId(1L)).thenReturn(List.of(tp));
        when(matchPlayerStatMapper.findStatsByTeamPlayerId(1L)).thenReturn(Optional.empty());
        when(usernameCache.get(uuid)).thenReturn("Notch");

        GameType gameType = new GameType();
        gameType.setName("BEDWARS");
        gameType.setDisplayName("Bed Wars");
        gameType.setRanked(false);
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(gameType));

        CreateMatchRequest request = new CreateMatchRequest("BEDWARS", "DISCORD_BOT",
                List.of(new TeamRequest(3, List.of(uuid)),
                        new TeamRequest(1, List.of())), null);

        MatchResponse response = matchService.createMatch(request);

        assertThat(response.gameType()).isEqualTo("BEDWARS");
        assertThat(response.teams()).hasSize(1);
        assertThat(response.teams().getFirst().players()).hasSize(1);
    }

    @Test
    void createMatch_ranked_wrongTeamSize_throwsInvalidTeamSize() {
        GameType gameType = new GameType();
        gameType.setName("DUEL_2V2");
        gameType.setDisplayName("Duel 2v2");
        gameType.setRanked(true);
        gameType.setTeamSize(2);
        when(gameTypeMapper.findByName("DUEL_2V2")).thenReturn(Optional.of(gameType));

        CreateMatchRequest request = new CreateMatchRequest("DUEL_2V2", "DISCORD_BOT",
                List.of(new TeamRequest(3, List.of(UUID.randomUUID(), UUID.randomUUID())),
                        new TeamRequest(1, List.of(UUID.randomUUID()))), null);

        assertThatThrownBy(() -> matchService.createMatch(request))
                .isInstanceOf(InvalidTeamSizeException.class);
        verify(playerMapper, never()).insertIfAbsent(any());
        verify(matchMapper, never()).insert(any(Match.class));
    }

    @Test
    void createMatch_duplicatePlayerAcrossTeams_throwsDuplicatePlayer() {
        UUID duplicated = UUID.randomUUID();

        GameType gameType = new GameType();
        gameType.setName("BEDWARS");
        gameType.setDisplayName("Bed Wars");
        gameType.setRanked(false);
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(gameType));

        CreateMatchRequest request = new CreateMatchRequest("BEDWARS", "DISCORD_BOT",
                List.of(new TeamRequest(3, List.of(duplicated)),
                        new TeamRequest(1, List.of(duplicated))), null);

        assertThatThrownBy(() -> matchService.createMatch(request))
                .isInstanceOf(DuplicatePlayerInMatchException.class);
        verify(matchMapper, never()).insert(any(Match.class));
    }

    @Test
    void createMatch_unranked_teamSizeNotEnforced() {
        // Non-ranked game types accept arbitrary team compositions: team_size
        // is only enforced for ranked game types.
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();

        doAnswer(inv -> {
            Match m = inv.getArgument(0);
            m.setId(1L);
            m.setPlayedAt(OffsetDateTime.now());
            return null;
        }).when(matchMapper).insert(any(Match.class));
        doAnswer(inv -> {
            Team t = inv.getArgument(0);
            t.setId(1L);
            return null;
        }).when(teamMapper).insert(any(Team.class));
        doAnswer(inv -> {
            TeamPlayer tp = inv.getArgument(0);
            tp.setId(1L);
            return null;
        }).when(teamPlayerMapper).insert(any(TeamPlayer.class));

        Match match = new Match();
        match.setId(1L);
        match.setGameType("BEDWARS");
        match.setSource("DISCORD_BOT");
        match.setPlayedAt(OffsetDateTime.now());
        when(matchMapper.findById(1L)).thenReturn(Optional.of(match));
        when(teamMapper.findByMatchId(1L)).thenReturn(List.of());

        GameType gameType = new GameType();
        gameType.setName("BEDWARS");
        gameType.setDisplayName("Bed Wars");
        gameType.setRanked(false);
        gameType.setTeamSize(1);
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(gameType));

        CreateMatchRequest request = new CreateMatchRequest("BEDWARS", "DISCORD_BOT",
                List.of(new TeamRequest(3, List.of(p1, p2)),
                        new TeamRequest(1, List.of(p3))), null);

        MatchResponse response = matchService.createMatch(request);

        assertThat(response.gameType()).isEqualTo("BEDWARS");
    }

    private Match storedMatch(String source) {
        Match match = new Match();
        match.setId(7L);
        match.setGameType("BEDWARS");
        match.setSource(source);
        match.setPlayedAt(OffsetDateTime.now());
        when(matchMapper.findById(7L)).thenReturn(Optional.of(match));
        when(teamMapper.findByMatchId(7L)).thenReturn(List.of());
        return match;
    }

    @Test
    void getMatch_registeredSource_carriesItsNameAndKind_REQ_033_05() {
        storedMatch("eu-test-server");
        Source source = new Source();
        source.setName("eu-test-server");
        source.setDisplayName("Hy Sea's EU server");
        source.setKind("custom_server");
        when(sourceMapper.findByName("eu-test-server")).thenReturn(Optional.of(source));

        MatchResponse response = matchService.getMatch(7L);

        assertThat(response.source()).isEqualTo("eu-test-server");
        assertThat(response.sourceDisplayName()).isEqualTo("Hy Sea's EU server");
        assertThat(response.sourceKind()).isEqualTo("custom_server");
    }

    @Test
    void getMatch_unregisteredSource_hasNoNameAndNoKind_REQ_033_05() {
        storedMatch("nowhere");
        when(sourceMapper.findByName("nowhere")).thenReturn(Optional.empty());

        MatchResponse response = matchService.getMatch(7L);

        assertThat(response.source()).isEqualTo("nowhere");
        assertThat(response.sourceDisplayName()).isNull();
        assertThat(response.sourceKind()).isNull();
    }

    @Test
    void getMatch_notFound_throwsException() {
        when(matchMapper.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchService.getMatch(99L))
                .isInstanceOf(MatchNotFoundException.class);
    }

    @Test
    void getMatchesByGameType_returnsPage() {
        GameType gameType = new GameType();
        gameType.setName("BEDWARS");
        gameType.setDisplayName("Bed Wars");
        gameType.setRanked(false);
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(gameType));

        Match match = new Match();
        match.setId(1L);
        match.setGameType("BEDWARS");
        match.setSource("DISCORD_BOT");
        match.setPlayedAt(OffsetDateTime.now());
        when(matchMapper.countByGameType("BEDWARS", false)).thenReturn(1L);
        when(matchMapper.findByGameType("BEDWARS", false, 20, 0)).thenReturn(List.of(match));
        when(matchMapper.findById(1L)).thenReturn(Optional.of(match));
        when(teamMapper.findByMatchId(1L)).thenReturn(List.of());

        MatchListResponse response = matchService.getMatchesByGameType("BEDWARS", 0, 20);

        assertThat(response.gameType()).isEqualTo("BEDWARS");
        assertThat(response.gameTypeDisplayName()).isEqualTo("Bed Wars");
        assertThat(response.total()).isEqualTo(1L);
        assertThat(response.content()).hasSize(1);
    }

    @Test
    void getMatchesByGameType_unknownGameType_throwsException() {
        when(gameTypeMapper.findByName("UNKNOWN")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchService.getMatchesByGameType("UNKNOWN", 0, 20))
                .isInstanceOf(GameTypeNotFoundException.class);
    }

    @Test
    void deleteMatch_ranked_marksDirty() {
        Match match = new Match();
        match.setId(1L);
        match.setGameType("BEDWARS");
        match.setRankedSeasonId(10L);
        when(matchMapper.findById(1L)).thenReturn(Optional.of(match));

        matchService.deleteMatch(1L);

        verify(matchMapper).deleteById(1L);
        verify(rankedSeasonMapper).markEloDirty(10L);
    }

    @Test
    void deleteMatch_nonRanked_doesNotMarkDirty() {
        Match match = new Match();
        match.setId(2L);
        match.setGameType("BEDWARS");
        match.setRankedSeasonId(null);
        when(matchMapper.findById(2L)).thenReturn(Optional.of(match));

        matchService.deleteMatch(2L);

        verify(matchMapper).deleteById(2L);
        verify(rankedSeasonMapper, never()).markEloDirty(any());
    }

    @Test
    void deleteMatch_notFound_throwsException() {
        when(matchMapper.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchService.deleteMatch(99L))
                .isInstanceOf(MatchNotFoundException.class);
    }

    // ---- Idempotency (spec 002) -------------------------------------------------------------------

    private static final String SOURCE = "hysea-server";
    private static final String KEY = "game-1";

    private GameType nonRanked() {
        GameType gameType = new GameType();
        gameType.setName("BEDWARS");
        gameType.setDisplayName("Bed Wars");
        gameType.setRanked(false);
        return gameType;
    }

    /** Stubs the stored match 7 (key {@link #KEY}) with two teams: (score 3, [a]) and (score 1, [b]). */
    private void storedMatch(String gameType, UUID a, UUID b) {
        Match stored = new Match();
        stored.setId(7L);
        stored.setGameType(gameType);
        stored.setSource(SOURCE);
        stored.setPlayedAt(OffsetDateTime.now());
        stored.setIdempotencyKey(KEY);
        when(matchMapper.findByIdempotencyKey(SOURCE, KEY)).thenReturn(Optional.of(stored));
        when(matchMapper.findById(7L)).thenReturn(Optional.of(stored));
        Team t1 = new Team();
        t1.setId(71L);
        t1.setScore(3);
        Team t2 = new Team();
        t2.setId(72L);
        t2.setScore(1);
        when(teamMapper.findByMatchId(7L)).thenReturn(List.of(t1, t2));
        when(teamPlayerMapper.findByTeamId(71L)).thenReturn(List.of(teamPlayer(711L, 71L, a)));
        when(teamPlayerMapper.findByTeamId(72L)).thenReturn(List.of(teamPlayer(721L, 72L, b)));
    }

    private TeamPlayer teamPlayer(long id, long teamId, UUID uuid) {
        TeamPlayer tp = new TeamPlayer();
        tp.setId(id);
        tp.setTeamId(teamId);
        tp.setPlayerUuid(uuid);
        return tp;
    }

    private void assertNothingWritten() {
        verify(matchMapper, never()).insert(any(Match.class));
        verifyNoInteractions(eloRecomputeService, matchWebhookClient, playerMapper, rankedSeasonMapper);
    }

    /** Stubs the insert of a new match with the given id and the reads that follow it. */
    private void newMatchWithId(long id) {
        doAnswer(inv -> {
            Match m = inv.getArgument(0);
            m.setId(id);
            return null;
        }).when(matchMapper).insert(any(Match.class));
        Match created = new Match();
        created.setId(id);
        created.setGameType("BEDWARS");
        when(matchMapper.findById(id)).thenReturn(Optional.of(created));
    }

    @Test
    void recordMatch_newKey_storesTheKeyAndCreates_REQ_002_01() {
        UUID uuid = UUID.randomUUID();
        when(matchMapper.findByIdempotencyKey(SOURCE, KEY)).thenReturn(Optional.empty());
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(nonRanked()));
        newMatchWithId(1L);

        MatchRecording recording = matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(3, List.of(uuid)), new TeamRequest(1, List.of())), null), KEY);

        assertThat(recording.created()).isTrue();
        assertThat(recording.match().id()).isEqualTo(1L);
        ArgumentCaptor<Match> inserted = ArgumentCaptor.forClass(Match.class);
        InOrder order = inOrder(matchMapper);
        order.verify(matchMapper).lockIdempotencyKey(SOURCE, KEY);
        order.verify(matchMapper).findByIdempotencyKey(SOURCE, KEY);
        order.verify(matchMapper).insert(inserted.capture());
        assertThat(inserted.getValue().getIdempotencyKey()).isEqualTo(KEY);
        // REQ-036-12: the webhook carries the key, the id of the game's live
        ArgumentCaptor<MatchWebhookPayload> payload = ArgumentCaptor.forClass(MatchWebhookPayload.class);
        verify(matchWebhookClient).notifyMatchResult(payload.capture());
        assertThat(payload.getValue().getIdempotencyKey()).isEqualTo(KEY);
    }

    @Test
    void recordMatch_modifiers_areStoredAsJson_REQ_010_08() throws Exception {
        UUID uuid = UUID.randomUUID();
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(nonRanked()));
        newMatchWithId(1L);

        matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(3, List.of(uuid)), new TeamRequest(1, List.of())), null,
                java.util.Map.of("no-collision", true, "perks", 20)), null);

        ArgumentCaptor<Match> inserted = ArgumentCaptor.forClass(Match.class);
        verify(matchMapper).insert(inserted.capture());
        assertThat(new ObjectMapper().readTree(inserted.getValue().getModifiers()))
                .isEqualTo(new ObjectMapper().readTree("{\"no-collision\":true,\"perks\":20}"));
    }

    @Test
    void recordMatch_noModifiers_storeNone_REQ_010_09() {
        UUID uuid = UUID.randomUUID();
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(nonRanked()));
        newMatchWithId(1L);

        matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(3, List.of(uuid)), new TeamRequest(1, List.of())), null), null);

        ArgumentCaptor<Match> inserted = ArgumentCaptor.forClass(Match.class);
        verify(matchMapper).insert(inserted.capture());
        assertThat(inserted.getValue().getModifiers()).isNull();
    }

    @Test
    void recordMatch_sameKeySameContent_returnsTheExistingMatchWithoutSideEffect_REQ_002_02_REQ_002_03() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        storedMatch("BEDWARS", a, b);

        MatchRecording recording = matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(3, List.of(a)), new TeamRequest(1, List.of(b))), null), KEY);

        assertThat(recording.created()).isFalse();
        assertThat(recording.match().id()).isEqualTo(7L);
        assertThat(recording.match().teams()).hasSize(2);
        assertNothingWritten();
        verify(matchMapper).lockIdempotencyKey(SOURCE, KEY);
    }

    @Test
    void recordMatch_teamsInAnotherOrderAndOtherStats_isTheSameMatch_REQ_002_10() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        storedMatch("BEDWARS", a, b);

        MatchRecording recording = matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(1, List.of(b)), new TeamRequest(3, List.of(a))),
                Map.of(a, Map.<String, Object>of("kills", 99))), KEY);

        assertThat(recording.created()).isFalse();
        assertNothingWritten();
    }

    @Test
    void recordMatch_sameKeyDifferentScore_isRefused_REQ_002_10() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        storedMatch("BEDWARS", a, b);

        assertThatThrownBy(() -> matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(3, List.of(a)), new TeamRequest(2, List.of(b))), null), KEY))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        assertNothingWritten();
    }

    @Test
    void recordMatch_sameKeyDifferentPlayer_isRefused_REQ_002_10() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        storedMatch("BEDWARS", a, b);

        assertThatThrownBy(() -> matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(3, List.of(a)), new TeamRequest(1, List.of(UUID.randomUUID()))), null), KEY))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        assertNothingWritten();
    }

    @Test
    void recordMatch_sameKeyDifferentGameType_isRefused_REQ_002_10() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        storedMatch("BEDWARS", a, b);

        assertThatThrownBy(() -> matchService.recordMatch(new CreateMatchRequest("SKYWARS", SOURCE,
                List.of(new TeamRequest(3, List.of(a)), new TeamRequest(1, List.of(b))), null), KEY))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        assertNothingWritten();
    }

    @Test
    void recordMatch_sameKeyInAnotherSource_isANewMatch_REQ_002_07() {
        UUID uuid = UUID.randomUUID();
        when(matchMapper.findByIdempotencyKey("other", KEY)).thenReturn(Optional.empty());
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(nonRanked()));
        newMatchWithId(2L);

        MatchRecording recording = matchService.recordMatch(new CreateMatchRequest("BEDWARS", "other",
                List.of(new TeamRequest(3, List.of(uuid)), new TeamRequest(1, List.of())), null), KEY);

        assertThat(recording.created()).isTrue();
        verify(matchMapper).lockIdempotencyKey("other", KEY);
    }

    @Test
    void recordMatch_noKey_skipsTheLockAndTheLookup_REQ_002_06() {
        UUID uuid = UUID.randomUUID();
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(nonRanked()));
        newMatchWithId(3L);

        MatchRecording recording = matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(3, List.of(uuid)), new TeamRequest(1, List.of())), null), null);

        assertThat(recording.created()).isTrue();
        verify(matchMapper, never()).lockIdempotencyKey(any(), any());
        verify(matchMapper, never()).findByIdempotencyKey(any(), any());
        ArgumentCaptor<Match> inserted = ArgumentCaptor.forClass(Match.class);
        verify(matchMapper).insert(inserted.capture());
        assertThat(inserted.getValue().getIdempotencyKey()).isNull();
    }

    // ---- KI-06: titles are percentiles, so a ranked match can change other players' titles ----

    private static PlayerEloSnapshot title(UUID uuid, String rankTitle) {
        PlayerEloSnapshot snapshot = new PlayerEloSnapshot();
        snapshot.setPlayerUuid(uuid);
        snapshot.setRankTitle(rankTitle);
        return snapshot;
    }

    private static Player verified(UUID uuid, String discordId) {
        Player player = new Player();
        player.setUuid(uuid);
        player.setDiscordId(discordId);
        return player;
    }

    @Test
    void createMatch_ranked_theWebhookAlsoCarriesTheTitlesThatChangedForOtherPlayers_KI_06() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID bystanderChanged = UUID.randomUUID();
        UUID bystanderSame = UUID.randomUUID();
        GameType gameType = new GameType();
        gameType.setName("DUEL");
        gameType.setDisplayName("Duel");
        gameType.setRanked(true);
        gameType.setTeamSize(1);
        when(gameTypeMapper.findByName("DUEL")).thenReturn(Optional.of(gameType));
        RankedSeason season = new RankedSeason();
        season.setId(4L);
        when(rankedSeasonMapper.lockActiveByGameType("DUEL")).thenReturn(Optional.of(season));
        doAnswer(inv -> {
            inv.getArgument(0, Match.class).setId(9L);
            return null;
        }).when(matchMapper).insert(any(Match.class));
        doAnswer(inv -> {
            inv.getArgument(0, Team.class).setId(100L + inv.getArgument(0, Team.class).getScore());
            return null;
        }).when(teamMapper).insert(any(Team.class));
        doAnswer(inv -> {
            inv.getArgument(0, TeamPlayer.class).setId(1L);
            return null;
        }).when(teamPlayerMapper).insert(any(TeamPlayer.class));
        Match stored = new Match();
        stored.setId(9L);
        stored.setGameType("DUEL");
        stored.setRankedSeasonId(4L);
        when(matchMapper.findById(9L)).thenReturn(Optional.of(stored));
        // the season before the match, then after it: the bystander drops from Silver to Bronze, the other stays Gold
        when(eloMapper.findAllEloBySeasonId(4L)).thenReturn(
                List.of(title(a, "Gold"), title(b, "Silver"), title(bystanderChanged, "Silver"), title(bystanderSame, "Gold")),
                List.of(title(a, "Platinum"), title(b, "Bronze"), title(bystanderChanged, "Bronze"), title(bystanderSame, "Gold")));
        // like the database, answer only for the players asked about
        List<Player> everyone = List.of(
                verified(a, "d-a"), verified(b, "d-b"), verified(bystanderChanged, "d-c"), verified(bystanderSame, "d-d"));
        when(playerMapper.findByUuids(any())).thenAnswer(inv -> {
            java.util.Collection<UUID> asked = inv.getArgument(0);
            return everyone.stream().filter(p -> asked.contains(p.getUuid())).toList();
        });
        List<PlayerEloSnapshot> after = List.of(
                title(a, "Platinum"), title(b, "Bronze"), title(bystanderChanged, "Bronze"), title(bystanderSame, "Gold"));
        when(eloMapper.findEloByUuidsAndSeason(any(), org.mockito.ArgumentMatchers.eq(4L))).thenAnswer(inv -> {
            java.util.Collection<UUID> asked = inv.getArgument(0);
            return after.stream().filter(e -> asked.contains(e.getPlayerUuid())).toList();
        });

        matchService.createMatch(new CreateMatchRequest("DUEL", "DISCORD_BOT",
                List.of(new TeamRequest(3, List.of(a)), new TeamRequest(1, List.of(b))), null));

        ArgumentCaptor<MatchWebhookPayload> payload = ArgumentCaptor.forClass(MatchWebhookPayload.class);
        verify(matchWebhookClient).notifyMatchResult(payload.capture());
        assertThat(payload.getValue().getPlayerRanks()).extracting(PlayerRankEntry::discordId)
                .as("the match's players and the bystander whose title changed, not the one whose title did not")
                .containsExactlyInAnyOrder("d-a", "d-b", "d-c");
    }

    // ---- Spec 034: the cap of a ranked score --------------------------------------------------------

    private GameType oneVsOne(boolean ranked) {
        GameType gameType = new GameType();
        gameType.setName("DUEL_1V1");
        gameType.setDisplayName("Duel 1v1");
        gameType.setRanked(ranked);
        gameType.setTeamSize(1);
        when(gameTypeMapper.findByName("DUEL_1V1")).thenReturn(Optional.of(gameType));
        return gameType;
    }

    @Test
    void createMatch_ranked_scoreAboveFour_isRefused_REQ_034_07() {
        oneVsOne(true);
        CreateMatchRequest request = new CreateMatchRequest("DUEL_1V1", "discord_bot",
                List.of(new TeamRequest(5, List.of(UUID.randomUUID())),
                        new TeamRequest(0, List.of(UUID.randomUUID()))), null);

        assertThatThrownBy(() -> matchService.createMatch(request))
                .isInstanceOf(ScoreOutOfRangeException.class)
                .hasMessageContaining("at most 4");
        verify(matchMapper, never()).insert(any(Match.class));
    }

    @Test
    void requireRankedScore_acceptsFourAndScoresOfAMatchThatIsNotRanked_REQ_034_07() {
        GameType ranked = new GameType();
        ranked.setName("R");
        ranked.setRanked(true);
        GameType notRanked = new GameType();
        notRanked.setName("N");
        notRanked.setRanked(false);

        MatchService.requireRankedScore(ranked, 4);
        MatchService.requireRankedScore(ranked, 0);
        MatchService.requireRankedScore(notRanked, 5);
        assertThatThrownBy(() -> MatchService.requireRankedScore(ranked, 5))
                .isInstanceOf(ScoreOutOfRangeException.class);
    }

    // ---- spec 038: private matches (ADR-0036)

    @Test
    void recordMatch_privateRankedMatch_isRefused_REQ_038_13() {
        GameType ranked = nonRanked();
        ranked.setRanked(true);
        ranked.setTeamSize(1);
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(ranked));

        assertThatThrownBy(() -> matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(1, List.of(UUID.randomUUID())), new TeamRequest(0, List.of(UUID.randomUUID()))),
                null, null, true), null))
                .isInstanceOf(PrivateRankedMatchException.class);
        assertNothingWritten();
    }

    @Test
    void recordMatch_privateMatch_isStoredPrivate_REQ_038_12() {
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(nonRanked()));
        newMatchWithId(3L);

        matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(1, List.of(UUID.randomUUID())), new TeamRequest(0, List.of(UUID.randomUUID(), UUID.randomUUID()))),
                null, null, true), null);

        ArgumentCaptor<Match> inserted = ArgumentCaptor.forClass(Match.class);
        verify(matchMapper).insert(inserted.capture());
        assertThat(inserted.getValue().isPrivateMatch()).isTrue();
    }

    @Test
    void recordMatch_sameKeyButPrivate_isRefused_REQ_038_13() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        storedMatch("BEDWARS", a, b);

        assertThatThrownBy(() -> matchService.recordMatch(new CreateMatchRequest("BEDWARS", SOURCE,
                List.of(new TeamRequest(3, List.of(a)), new TeamRequest(1, List.of(b))), null, null, true), KEY))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        assertNothingWritten();
    }

    // ---- spec 068: cancelling a match by agreement (ADR-0052) ----------------------------------------

    private static GameType rankedType(String name) {
        GameType gameType = new GameType();
        gameType.setName(name);
        gameType.setDisplayName(name);
        gameType.setRanked(true);
        return gameType;
    }

    private static GameType notRankedType(String name) {
        GameType gameType = new GameType();
        gameType.setName(name);
        gameType.setDisplayName(name);
        gameType.setRanked(false);
        return gameType;
    }

    private Match cancellableMatch(long id, String gameType, Long rankedSeasonId) {
        Match match = new Match();
        match.setId(id);
        match.setGameType(gameType);
        match.setRankedSeasonId(rankedSeasonId);
        match.setPlayedAt(OffsetDateTime.now().minusMinutes(30));
        when(matchMapper.findById(id)).thenReturn(Optional.of(match));
        return match;
    }

    @Test
    void cancelMatch_ranked_withinWindow_cancelsAndMarksDirty_REQ_068_03_REQ_068_04() {
        cancellableMatch(1L, "BEDWARS", 10L);
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(rankedType("BEDWARS")));
        when(matchMapper.cancel(1L)).thenReturn(1);
        when(teamMapper.findByMatchId(1L)).thenReturn(List.of());

        MatchResponse response = matchService.cancelMatch(1L);

        assertThat(response.id()).isEqualTo(1L);
        verify(matchMapper).cancel(1L);
        verify(rankedSeasonMapper).markEloDirty(10L);
    }

    @Test
    void cancelMatch_notRanked_isRefused_REQ_068_01() {
        cancellableMatch(2L, "CLASSIC", null);
        when(gameTypeMapper.findByName("CLASSIC")).thenReturn(Optional.of(notRankedType("CLASSIC")));

        assertThatThrownBy(() -> matchService.cancelMatch(2L)).isInstanceOf(MatchNotCancellableException.class);
        verify(matchMapper, never()).cancel(any());
        verify(rankedSeasonMapper, never()).markEloDirty(any());
    }

    @Test
    void cancelMatch_alreadyCancelled_isRefused_REQ_068_03() {
        Match match = cancellableMatch(3L, "BEDWARS", 10L);
        match.setCancelledAt(OffsetDateTime.now().minusMinutes(1));

        assertThatThrownBy(() -> matchService.cancelMatch(3L)).isInstanceOf(MatchAlreadyCancelledException.class);
        verifyNoInteractions(gameTypeMapper);
        verify(matchMapper, never()).cancel(any());
        verify(rankedSeasonMapper, never()).markEloDirty(any());
    }

    @Test
    void cancelMatch_olderThanOneHour_isRefused_REQ_068_03() {
        Match match = cancellableMatch(4L, "BEDWARS", 10L);
        match.setPlayedAt(OffsetDateTime.now().minusHours(2));
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(rankedType("BEDWARS")));

        assertThatThrownBy(() -> matchService.cancelMatch(4L)).isInstanceOf(MatchCancelWindowExpiredException.class);
        verify(matchMapper, never()).cancel(any());
        verify(rankedSeasonMapper, never()).markEloDirty(any());
    }

    @Test
    void cancelMatch_concurrentlyAlreadyCancelled_isRefused_REQ_068_03() {
        cancellableMatch(5L, "BEDWARS", 10L);
        when(gameTypeMapper.findByName("BEDWARS")).thenReturn(Optional.of(rankedType("BEDWARS")));
        when(matchMapper.cancel(5L)).thenReturn(0);

        assertThatThrownBy(() -> matchService.cancelMatch(5L)).isInstanceOf(MatchAlreadyCancelledException.class);
        verify(rankedSeasonMapper, never()).markEloDirty(any());
    }

    @Test
    void cancelMatch_notFound_throwsException() {
        when(matchMapper.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchService.cancelMatch(99L)).isInstanceOf(MatchNotFoundException.class);
    }

    @Test
    void getCancellableMatches_mapsEachMatch_REQ_068_02() {
        UUID uuid = UUID.randomUUID();
        Match match = cancellableMatch(6L, "BEDWARS", null);
        when(teamMapper.findByMatchId(6L)).thenReturn(List.of());
        when(matchMapper.findCancellableForPlayer(org.mockito.ArgumentMatchers.eq(uuid), any())).thenReturn(List.of(match));

        List<MatchResponse> cancellable = matchService.getCancellableMatches(uuid);

        assertThat(cancellable).singleElement().satisfies(m -> assertThat(m.id()).isEqualTo(6L));
    }
}
