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
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spec 067: V39 adds {@code stats_version} once to every stored stats object that has none, from its shape
 * (REQ-067-03), an ambiguous one from the other players of its match (REQ-067-04), and leaves any other shape
 * without a version (REQ-067-05). Flyway stops at V38, the rows are seeded, then V39 is applied once.
 */
@Testcontainers
class MatchStatsVersionMigrationIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String COUNTS =
            "{\"playtime_milliseconds\": 48210, \"arrows_shot\": 12, \"tripleshot_used\": 2, \"double_jumps_used\": 3, \"repulsors_used\": 1}";
    private static final String SHAPE_2 = "{\"playtime_milliseconds\": 1000, \"arrows\": [[100, 1.0]], \"triple_shots\": [200],"
            + " \"double_jumps\": [300], \"repulsors\": [[400, []]], \"jumps\": [50], \"movement\": [[0, \"still\"]],"
            + " \"footing\": [[0, \"ground\"]], \"ping\": {\"min\": 40, \"avg\": 48, \"max\": 61}}";
    private static final String SHAPE_2_HOOK_OFF = "{\"playtime_milliseconds\": 1000, \"arrows\": [[100, 0.5]], \"triple_shots\": [],"
            + " \"double_jumps\": [300], \"repulsors\": []}";
    private static final String SHAPE_3 = "{\"playtime_milliseconds\": 1000, \"arrows\": [], \"triple_shots\": [],"
            + " \"double_jumps\": [[300, {\"yaw\": -90.9, \"pitch\": -1.0, \"push_h\": 0.6, \"push_y\": 0.71, \"push_yaw\": -90.9,"
            + " \"trigger\": \"feather\"}]], \"repulsors\": [], \"jumps\": [], \"movement\": [], \"footing\": [], \"ping\": null}";
    /** Shapes 2 and 3 read the same: no double jump. */
    private static final String EMPTY = "{\"playtime_milliseconds\": 0, \"arrows\": [], \"triple_shots\": [], \"double_jumps\": [],"
            + " \"repulsors\": [], \"jumps\": [], \"movement\": [], \"footing\": [], \"ping\": null}";
    /** Spec 061 alone (the local checks): the arrows and repulsors as plain times. */
    private static final String SPEC_061_ALONE = "{\"playtime_milliseconds\": 1000, \"arrows\": [100, 200], \"triple_shots\": [],"
            + " \"double_jumps\": [300], \"repulsors\": [400]}";
    private static final String UNKNOWN = "{\"kills\": 3}";
    private static final String ALREADY = "{\"stats_version\": 7, \"anything\": true}";

    private static final String DB = "stats_version";
    private static final Map<String, Long> ROW = new HashMap<>();

    @BeforeAll
    static void migrate() throws SQLException {
        try (Connection c = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             Statement st = c.createStatement()) {
            st.execute("CREATE DATABASE " + DB);
        }
        flyway("38").migrate();
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("INSERT INTO game_types (name, display_name, ranked) VALUES ('t', 'T', FALSE)");
            match(st, "counts", COUNTS, "counts-b", COUNTS);
            match(st, "shape2", SHAPE_2, "shape2-hookoff", SHAPE_2_HOOK_OFF);
            match(st, "shape3", SHAPE_3, "empty-with-3", EMPTY);
            match(st, "shape2-again", SHAPE_2, "empty-with-2", EMPTY);
            match(st, "empty-a", EMPTY, "empty-b", EMPTY);
            match(st, "spec061", SPEC_061_ALONE, "empty-with-061", EMPTY);
            match(st, "unknown", UNKNOWN, "blank", "{}");
            match(st, "already", ALREADY, "counts-c", COUNTS);
        }
        flyway(null).migrate();
    }

    @Test
    void eachShapeGetsItsVersion_REQ_067_03() throws SQLException {
        assertThat(version("counts")).isEqualTo("1");
        assertThat(version("counts-b")).isEqualTo("1");
        assertThat(version("shape2")).isEqualTo("2");
        assertThat(version("shape2-hookoff")).isEqualTo("2");
        assertThat(version("shape3")).isEqualTo("3");
    }

    @Test
    void noOtherKeyOrValueChanges_REQ_067_03() throws SQLException {
        assertThat(text("SELECT (stats - 'stats_version') = '" + SHAPE_2 + "'::jsonb FROM match_player_stat WHERE team_player_id = "
                + ROW.get("shape2"))).isEqualTo("t");
        assertThat(text("SELECT (stats - 'stats_version') = '" + COUNTS + "'::jsonb FROM match_player_stat WHERE team_player_id = "
                + ROW.get("counts"))).isEqualTo("t");
        assertThat(text("SELECT jsonb_typeof(stats->'stats_version') FROM match_player_stat WHERE team_player_id = "
                + ROW.get("shape3"))).isEqualTo("number");
    }

    @Test
    void anAmbiguousObjectTakesTheVersionOfItsMatch_REQ_067_04() throws SQLException {
        assertThat(version("empty-with-3")).isEqualTo("3");
        assertThat(version("empty-with-2")).isEqualTo("2");
        assertThat(version("empty-a")).isEqualTo("3");
        assertThat(version("empty-b")).isEqualTo("3");
        // the other player's shape is unknown, so nothing decides
        assertThat(version("empty-with-061")).isEqualTo("3");
    }

    @Test
    void anyOtherShapeStaysWithoutVersion_REQ_067_05() throws SQLException {
        assertThat(version("spec061")).isNull();
        assertThat(version("unknown")).isNull();
        assertThat(version("blank")).isNull();
        assertThat(text("SELECT stats = '" + SPEC_061_ALONE + "'::jsonb FROM match_player_stat WHERE team_player_id = "
                + ROW.get("spec061"))).isEqualTo("t");
    }

    @Test
    void aVersionAlreadyThereIsKept_REQ_067_03() throws SQLException {
        assertThat(version("already")).isEqualTo("7");
        assertThat(version("counts-c")).isEqualTo("1");
    }

    // ---- helpers

    /** A match of two teams of one player each, with the two stats objects. */
    private static void match(Statement st, String nameA, String statsA, String nameB, String statsB) throws SQLException {
        long matchId = id(st, "INSERT INTO match (game_type, source) VALUES ('t', 'hysea-server') RETURNING id");
        ROW.put(nameA, player(st, matchId, statsA));
        ROW.put(nameB, player(st, matchId, statsB));
    }

    private static long player(Statement st, long matchId, String stats) throws SQLException {
        long teamId = id(st, "INSERT INTO team (match_id, score) VALUES (" + matchId + ", 0) RETURNING id");
        String uuid = java.util.UUID.randomUUID().toString();
        st.execute("INSERT INTO player (uuid) VALUES ('" + uuid + "')");
        long teamPlayerId = id(st, "INSERT INTO team_player (team_id, player_uuid) VALUES (" + teamId + ", '" + uuid + "') RETURNING id");
        st.execute("INSERT INTO match_player_stat (team_player_id, stats) VALUES (" + teamPlayerId + ", '" + stats + "'::jsonb)");
        return teamPlayerId;
    }

    private static long id(Statement st, String sql) throws SQLException {
        try (ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static String version(String name) throws SQLException {
        return text("SELECT stats->>'stats_version' FROM match_player_stat WHERE team_player_id = " + ROW.get(name));
    }

    private static Flyway flyway(String target) {
        var config = Flyway.configure()
                .dataSource(url(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration");
        if (target != null) {
            config.target(target);
        }
        return config.load();
    }

    private static String url() {
        return postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + DB);
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(url(), postgres.getUsername(), postgres.getPassword());
    }

    private static String text(String sql) throws SQLException {
        try (Connection c = connect(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }
}
