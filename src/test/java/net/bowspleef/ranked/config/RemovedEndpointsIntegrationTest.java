package net.bowspleef.ranked.config;

import net.bowspleef.ranked.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * REQ-070-05: the endpoints of the Discord match flow (duel challenges, the queue, the parties) are gone: with a valid
 * key they answer as any unknown path, 404. Over a real HTTP connection, as {@link ErrorDispatchIntegrationTest}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RemovedEndpointsIntegrationTest extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    @Value("${api.key}")
    private String apiKey;

    private final HttpClient http = HttpClient.newHttpClient();

    private int status(String method, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Api-Key", apiKey)
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    void theDuelChallengesAreGone_REQ_070_05() throws Exception {
        assertThat(status("POST", "/api/v1/duel-challenges",
                "{\"challengerDiscordId\":\"1\",\"challengedDiscordId\":\"2\",\"gameType\":\"gt\"}")).isEqualTo(404);
        assertThat(status("GET", "/api/v1/duel-challenges/1", null)).isEqualTo(404);
        assertThat(status("POST", "/api/v1/duel-challenges/1/confirm?confirmerDiscordId=2", null)).isEqualTo(404);
    }

    @Test
    void theQueueIsGone_REQ_070_05() throws Exception {
        assertThat(status("GET", "/api/v1/queue", null)).isEqualTo(404);
        assertThat(status("POST", "/api/v1/queue", "{\"discordId\":\"1\",\"gameType\":\"gt\"}")).isEqualTo(404);
        assertThat(status("DELETE", "/api/v1/queue?discordId=1&gameType=gt", null)).isEqualTo(404);
    }

    @Test
    void thePartiesAreGone_REQ_070_05() throws Exception {
        assertThat(status("POST", "/api/v1/parties", "{\"leaderDiscordId\":\"1\"}")).isEqualTo(404);
        assertThat(status("GET", "/api/v1/parties/by-player/1", null)).isEqualTo(404);
        assertThat(status("DELETE", "/api/v1/parties/1?leaderDiscordId=1", null)).isEqualTo(404);
    }
}
