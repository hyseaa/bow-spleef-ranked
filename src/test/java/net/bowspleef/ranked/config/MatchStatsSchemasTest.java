package net.bowspleef.ranked.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec 067: the schemas of the match stats are read at start, versions 1 to n with no gap (REQ-067-02, REQ-067-06). */
class MatchStatsSchemasTest {

    @TempDir
    Path dir;

    private MatchStatsSchemas load(String... names) throws Exception {
        for (String name : names) {
            Files.writeString(dir.resolve(name), "{\"title\": \"" + name + "\"}");
        }
        return new MatchStatsSchemas(new PathMatchingResourcePatternResolver(), "file:" + dir.toAbsolutePath() + "/*.json");
    }

    @Test
    void theSchemasOfTheJarAreVersionsOneToThree_REQ_067_02() throws Exception {
        MatchStatsSchemas schemas = new MatchStatsSchemas();

        assertThat(schemas.versions()).containsExactly(1, 2, 3);
        assertThat(new String(schemas.file(3).orElseThrow(), StandardCharsets.UTF_8)).contains("\"const\": 3");
    }

    @Test
    void aGapRefusesToStart_REQ_067_02() {
        assertThatThrownBy(() -> load("1.json", "3.json"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("no gap");
    }

    @Test
    void noSchemaRefusesToStart_REQ_067_02() {
        assertThatThrownBy(this::load).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aFileThatIsNotAVersionRefusesToStart_REQ_067_02() {
        assertThatThrownBy(() -> load("1.json", "draft.json")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void eachVersionGivesItsFileAndAnUnknownOneNothing_REQ_067_06() throws Exception {
        MatchStatsSchemas schemas = load("2.json", "1.json");

        assertThat(schemas.versions()).isEqualTo(List.of(1, 2));
        assertThat(new String(schemas.file(2).orElseThrow(), StandardCharsets.UTF_8)).contains("2.json");
        assertThat(schemas.file(0)).isEmpty();
        assertThat(schemas.file(3)).isEmpty();
        assertThat(MatchStatsSchemas.path(2)).isEqualTo("/schemas/match-stats/2.json");
    }
}
