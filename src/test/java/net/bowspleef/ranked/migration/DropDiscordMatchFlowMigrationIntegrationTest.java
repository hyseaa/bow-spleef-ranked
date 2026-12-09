package net.bowspleef.ranked.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * REQ-070-07: V43 drops the six tables of the Discord match flow (duel challenges and their participants, the queue,
 * the parties with their members and invites) and leaves every other table and row as it was, a match pointed to by a
 * duel included. Runs Flyway by hand to stop at V42, seed every table, then apply V43.
 */
@Testcontainers
class DropDiscordMatchFlowMigrationIntegrationTest {

    private static final String ALICE = "00000000-0000-0000-0000-000000000001";
    private static final String BOB = "00000000-0000-0000-0000-000000000002";
    private static final List<String> DROPPED = List.of(
            "duel_challenge", "duel_challenge_participant", "queue", "party", "party_member", "party_invite");

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static Map<String, Long> keptBefore;

    @BeforeAll
    static void migrateSeedAndUpgrade() throws SQLException {
        flyway("42").migrate();
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("INSERT INTO game_types (name, display_name, ranked) VALUES ('gt', 'GT', TRUE)");
            st.execute("INSERT INTO player (uuid) VALUES ('" + ALICE + "'), ('" + BOB + "')");
            st.execute("INSERT INTO ranked_season (name, game_type, active, starts_at) VALUES ('S', 'gt', TRUE, NOW())");
            st.execute("INSERT INTO match (game_type, source, ranked_season_id) VALUES ('gt', 'discord_bot', 1)");
            st.execute("INSERT INTO team (match_id, score) VALUES (1, 2), (1, 1)");
            st.execute("INSERT INTO team_player (team_id, player_uuid) VALUES (1, '" + ALICE + "'), (2, '" + BOB + "')");
            st.execute("INSERT INTO player_season_elo (player_uuid, ranked_season_id, elo, matches_played, mu, sigma) "
                    + "VALUES ('" + ALICE + "', 1, 1010, 1, 26, 8), ('" + BOB + "', 1, 990, 1, 24, 8)");
            st.execute("INSERT INTO duel_challenge (challenger_uuid, challenged_uuid, game_type, status, match_id, expires_at) "
                    + "VALUES ('" + ALICE + "', '" + BOB + "', 'gt', 'COMPLETED', 1, NOW()),"
                    + " ('" + BOB + "', '" + ALICE + "', 'gt', 'PENDING', NULL, NOW() + INTERVAL '1 hour')");
            st.execute("INSERT INTO duel_challenge_participant (challenge_id, player_uuid, side) "
                    + "VALUES (1, '" + ALICE + "', 'CHALLENGER'), (1, '" + BOB + "', 'CHALLENGED')");
            st.execute("INSERT INTO queue (player_uuid, game_type, ranked_season_id, elo) VALUES ('" + ALICE + "', 'gt', 1, 1010)");
            st.execute("INSERT INTO party (leader_uuid) VALUES ('" + ALICE + "')");
            st.execute("INSERT INTO party_member (party_id, player_uuid) VALUES (1, '" + ALICE + "')");
            st.execute("INSERT INTO party_invite (party_id, player_uuid, expires_at) VALUES (1, '" + BOB + "', NOW() + INTERVAL '1 hour')");
        }
        assertThat(tables()).containsAll(DROPPED);
        keptBefore = rowCounts();

        flyway(null).migrate();
    }

    @Test
    void theSixTablesOfTheFlowAreGone_REQ_070_07() throws SQLException {
        assertThat(tables()).doesNotContainAnyElementsOf(DROPPED);
    }

    @Test
    void everyOtherTableKeepsItsRows_REQ_070_07() throws SQLException {
        Map<String, Long> after = rowCounts();
        after.remove("flyway_schema_history");
        Map<String, Long> before = new TreeMap<>(keptBefore);
        before.remove("flyway_schema_history");
        assertThat(after).isEqualTo(before);
        assertThat(after).containsEntry("match", 1L).containsEntry("team", 2L).containsEntry("team_player", 2L)
                .containsEntry("player_season_elo", 2L).containsEntry("player", 2L);
    }

    private static List<String> tables() throws SQLException {
        List<String> names = new ArrayList<>();
        try (Connection c = connect(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT table_name FROM information_schema.tables "
                     + "WHERE table_schema = 'public' AND table_type = 'BASE TABLE'")) {
            while (rs.next()) {
                names.add(rs.getString(1));
            }
        }
        return names;
    }

    /** The row count of every table that is not one of the six dropped. */
    private static Map<String, Long> rowCounts() throws SQLException {
        Map<String, Long> counts = new TreeMap<>();
        for (String table : tables()) {
            if (DROPPED.contains(table)) {
                continue;
            }
            try (Connection c = connect(); Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM \"" + table + "\"")) {
                rs.next();
                counts.put(table, rs.getLong(1));
            }
        }
        return counts;
    }

    private static Flyway flyway(String target) {
        var config = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration");
        if (target != null) {
            config.target(target);
        }
        return config.load();
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }
}
