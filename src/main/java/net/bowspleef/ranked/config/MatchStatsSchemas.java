package net.bowspleef.ranked.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The JSON Schemas of the match stats (spec 067, ADR-0051), one file per {@code stats_version} in
 * {@code classpath:schemas/match-stats/<n>.json}, read once at start. The versions must run from 1 with no gap, or
 * the API refuses to start: a version the plugin sends always has its schema (REQ-067-02).
 */
@Slf4j
@Component
public class MatchStatsSchemas {

    static final String LOCATION = "classpath:schemas/match-stats/*.json";
    private static final Pattern FILE = Pattern.compile("(\\d+)\\.json");

    private final List<byte[]> files;

    public MatchStatsSchemas() throws IOException {
        this(new PathMatchingResourcePatternResolver(), LOCATION);
    }

    MatchStatsSchemas(ResourcePatternResolver resolver, String location) throws IOException {
        TreeMap<Integer, byte[]> byVersion = new TreeMap<>();
        for (Resource resource : resolver.getResources(location)) {
            Matcher m = FILE.matcher(String.valueOf(resource.getFilename()));
            if (!m.matches()) {
                throw new IllegalStateException("Unexpected file among the match stats schemas: " + resource.getFilename());
            }
            try (InputStream in = resource.getInputStream()) {
                byVersion.put(Integer.parseInt(m.group(1)), in.readAllBytes());
            }
        }
        if (byVersion.isEmpty()) {
            throw new IllegalStateException("No match stats schema found at " + location);
        }
        int expected = 1;
        for (int version : byVersion.keySet()) {
            if (version != expected) {
                throw new IllegalStateException("The match stats schemas must run from 1 with no gap: found "
                        + byVersion.keySet());
            }
            expected++;
        }
        this.files = Collections.unmodifiableList(new ArrayList<>(byVersion.values()));
        log.info("Match stats schemas loaded: versions 1 to {}", files.size());
    }

    /** The versions served, from 1 to the latest. */
    public List<Integer> versions() {
        List<Integer> versions = new ArrayList<>(files.size());
        for (int v = 1; v <= files.size(); v++) {
            versions.add(v);
        }
        return versions;
    }

    /** The path a schema is served at (REQ-067-06), from the API's root. */
    public static String path(int version) {
        return "/schemas/match-stats/" + version + ".json";
    }

    /** The bytes of a version's schema; empty for a version not served. */
    public Optional<byte[]> file(int version) {
        if (version < 1 || version > files.size()) {
            return Optional.empty();
        }
        return Optional.of(files.get(version - 1).clone());
    }
}
