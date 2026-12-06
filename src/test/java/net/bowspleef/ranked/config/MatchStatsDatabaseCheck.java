package net.bowspleef.ranked.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.ValidationMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spec 067, REQ-067-07 (T11): every stats object of a database, after V39, validates against the schema of its
 * version. Not part of the build: run by hand against a copy of production,
 * {@code ./mvnw test -Dtest=MatchStatsDatabaseCheck -Dstats.check.url=jdbc:postgresql://localhost:5401/bowspleef_prod_copy
 * -Dstats.check.user=... -Dstats.check.password=...}. It prints the count per version and the rows left without one.
 */
@EnabledIfSystemProperty(named = "stats.check.url", matches = ".+")
class MatchStatsDatabaseCheck {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void everyStoredStatsObjectValidatesAgainstTheSchemaOfItsVersion_REQ_067_07() throws Exception {
        Map<String, Integer> counts = new TreeMap<>();
        List<String> invalid = new ArrayList<>();
        Map<Integer, JsonSchema> schemas = new TreeMap<>();
        try (Connection c = DriverManager.getConnection(System.getProperty("stats.check.url"),
                System.getProperty("stats.check.user"), System.getProperty("stats.check.password"));
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT t.match_id, tp.player_uuid, s.stats::text FROM match_player_stat s "
                     + "JOIN team_player tp ON tp.id = s.team_player_id JOIN team t ON t.id = tp.team_id ORDER BY t.match_id")) {
            while (rs.next()) {
                JsonNode stats = JSON.readTree(rs.getString(3));
                JsonNode version = stats.get("stats_version");
                if (version == null) {
                    counts.merge("none", 1, Integer::sum);
                    System.out.println("[stats check] no version: match=" + rs.getLong(1) + ", player=" + rs.getString(2));
                    continue;
                }
                counts.merge(version.asText(), 1, Integer::sum);
                JsonSchema schema = schemas.computeIfAbsent(version.asInt(), v -> {
                    try {
                        return MatchStatsSchemaFilesTest.schema(v);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
                Set<ValidationMessage> errors = schema.validate(stats);
                if (!errors.isEmpty()) {
                    invalid.add("match=" + rs.getLong(1) + ", player=" + rs.getString(2) + ": " + errors);
                }
            }
        }
        System.out.println("[stats check] objects per version: " + counts);
        invalid.forEach(line -> System.out.println("[stats check] invalid: " + line));
        assertThat(invalid).isEmpty();
    }
}
