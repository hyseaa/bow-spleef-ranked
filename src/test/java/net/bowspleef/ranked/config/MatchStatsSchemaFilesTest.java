package net.bowspleef.ranked.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spec 067, REQ-067-07: each JSON Schema of the match stats accepts the objects of its version, with and without its
 * optional keys, and refuses the objects of the other versions.
 */
class MatchStatsSchemaFilesTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);

    static final String V1 = "{\"stats_version\": 1, \"playtime_milliseconds\": 48210, \"arrows_shot\": 12,"
            + " \"tripleshot_used\": 2, \"double_jumps_used\": 3, \"repulsors_used\": 1}";
    static final String V2 = "{\"stats_version\": 2, \"playtime_milliseconds\": 48210, \"arrows\": [[1840, 1.0], [3120, 0.574]],"
            + " \"triple_shots\": [9050], \"double_jumps\": [2210], \"repulsors\": [[27500, [{\"target\":"
            + " \"0e8a4c2e-1d1b-4a39-9a51-3c1f2b0d7e11\", \"distance\": 2.26, \"height\": 0.0, \"push_h\": 0.411, \"push_y\": 0.911}]],"
            + " [31000, []]], \"jumps\": [1200, 3400], \"movement\": [[0, \"still\"], [850, \"sprint\"]],"
            + " \"footing\": [[0, \"ground\"], [1200, \"air\"]], \"ping\": {\"min\": 40, \"avg\": 48, \"max\": 61}}";
    /** The packets could not be read (REQ-062-12): the four keys absent. */
    static final String V2_HOOK_OFF = "{\"stats_version\": 2, \"playtime_milliseconds\": 0, \"arrows\": [], \"triple_shots\": [],"
            + " \"double_jumps\": [], \"repulsors\": []}";
    static final String V3 = "{\"stats_version\": 3, \"playtime_milliseconds\": 48210, \"arrows\": [[1840, 1.0]],"
            + " \"triple_shots\": [9050, 30400], \"double_jumps\": [[2210, {\"yaw\": -90.9, \"pitch\": -1.0, \"push_h\": 0.6,"
            + " \"push_y\": 0.71, \"push_yaw\": -90.9, \"trigger\": \"feather\"}], [5000, {\"yaw\": 400.2, \"pitch\": -90.0,"
            + " \"push_h\": 0.0, \"push_y\": 1.3, \"push_yaw\": null, \"trigger\": \"flight\"}]], \"repulsors\": [[31000, []]],"
            + " \"jumps\": [], \"movement\": [[0, \"walk\"]], \"footing\": [[0, \"air\"]], \"ping\": null}";
    /** A player who left in the countdown (REQ-062-10). */
    static final String V3_COUNTDOWN = "{\"stats_version\": 3, \"playtime_milliseconds\": 0, \"arrows\": [], \"triple_shots\": [],"
            + " \"double_jumps\": [], \"repulsors\": [], \"jumps\": [], \"movement\": [], \"footing\": [], \"ping\": null}";

    private static final Map<Integer, List<String>> SAMPLES = Map.of(
            1, List.of(V1),
            2, List.of(V2, V2_HOOK_OFF),
            3, List.of(V3, V3_COUNTDOWN));

    static JsonSchema schema(int version) throws Exception {
        try (InputStream in = MatchStatsSchemaFilesTest.class.getResourceAsStream("/schemas/match-stats/" + version + ".json")) {
            assertThat(in).as("schema %d", version).isNotNull();
            return FACTORY.getSchema(JSON.readTree(in));
        }
    }

    private static Set<ValidationMessage> errors(int version, String stats) throws Exception {
        JsonNode node = JSON.readTree(stats);
        return schema(version).validate(node);
    }

    @Test
    void eachSchemaAcceptsTheObjectsOfItsVersion_REQ_067_07() throws Exception {
        for (var entry : SAMPLES.entrySet()) {
            for (String sample : entry.getValue()) {
                assertThat(errors(entry.getKey(), sample)).as("version %d: %s", entry.getKey(), sample).isEmpty();
            }
        }
    }

    @Test
    void eachSchemaRefusesTheObjectsOfTheOtherVersions_REQ_067_07() throws Exception {
        for (int version : SAMPLES.keySet()) {
            for (var other : SAMPLES.entrySet()) {
                if (other.getKey() == version) {
                    continue;
                }
                for (String sample : other.getValue()) {
                    assertThat(errors(version, sample)).as("schema %d, sample of %d", version, other.getKey()).isNotEmpty();
                    // the version alone does not make the difference: the shape is refused too
                    String relabelled = sample.replace("\"stats_version\": " + other.getKey(), "\"stats_version\": " + version);
                    if (!(version >= 2 && other.getKey() >= 2 && sample.contains("\"double_jumps\": []"))) {
                        assertThat(errors(version, relabelled)).as("schema %d, shape of %d", version, other.getKey()).isNotEmpty();
                    }
                }
            }
        }
    }

    @Test
    void aMissingRequiredKeyOrAnUnknownKeyIsRefused_REQ_067_07() throws Exception {
        assertThat(errors(3, V3.replace("\"triple_shots\": [9050, 30400], ", ""))).isNotEmpty();
        assertThat(errors(2, V2_HOOK_OFF.replace("}", ", \"kills\": 3}"))).isNotEmpty();
        assertThat(errors(3, V3.replace("\"feather\"", "\"click\""))).isNotEmpty();
    }

    @Test
    void everySchemaDescribesEachOfItsKeys_REQ_067_07() throws Exception {
        for (int version : SAMPLES.keySet()) {
            try (InputStream in = getClass().getResourceAsStream("/schemas/match-stats/" + version + ".json")) {
                JsonNode properties = JSON.readTree(in).get("properties");
                properties.fields().forEachRemaining(p ->
                        assertThat(p.getValue().hasNonNull("description")).as("v%d %s", version, p.getKey()).isTrue());
            }
        }
    }
}
