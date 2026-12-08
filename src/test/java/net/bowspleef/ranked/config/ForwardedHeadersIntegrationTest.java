package net.bowspleef.ranked.config;

import net.bowspleef.ranked.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * KI-89: behind the HTTPS proxy the API is called in plain HTTP; the OpenAPI document must still give the public
 * https address the proxy forwards in X-Forwarded-Proto and X-Forwarded-Host, or the Swagger UI's calls are blocked
 * as mixed content. Over a real connection, since the forwarded headers are read by Tomcat itself.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ForwardedHeadersIntegrationTest extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private String apiDocs(boolean forwarded) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api-docs"));
        if (forwarded) {
            request.header("X-Forwarded-Proto", "https").header("X-Forwarded-Host", "api.example.net");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString()).body();
    }

    @Test
    void theServerUrlIsTheForwardedHttpsAddress() throws Exception {
        assertThat(apiDocs(true)).contains("\"url\":\"https://api.example.net\"");
    }

    @Test
    void withoutTheHeadersTheServerUrlIsTheDirectOne() throws Exception {
        assertThat(apiDocs(false)).contains("\"url\":\"http://localhost:" + port + "\"");
    }
}
