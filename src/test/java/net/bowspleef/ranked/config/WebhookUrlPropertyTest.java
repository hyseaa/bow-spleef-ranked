package net.bowspleef.ranked.config;

import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.PropertiesPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spec 051, REQ-051-06: the bot's webhook address comes from WEBHOOK_URL, which the VPS's compose file sets to the bot
 * over the private network; without it, the address of the Hetzner VPS stays, so this change alone moves nothing.
 * The main application.properties is read from its path: the tests have their own on the class path.
 */
class WebhookUrlPropertyTest {

    private static String webhookUrl(Map<String, Object> variables) throws IOException {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addLast(new MapPropertySource("variables", variables));
        new PropertiesPropertySourceLoader().load("application", new FileSystemResource("src/main/resources/application.properties"))
                .forEach(source -> environment.getPropertySources().addLast(source));
        return environment.getProperty("webhook.url");
    }

    @Test
    void theWebhookFollowsWebhookUrl_REQ_051_06() throws IOException {
        assertThat(webhookUrl(Map.of("WEBHOOK_URL", "http://bot:3000/internal/match-result")))
                .isEqualTo("http://bot:3000/internal/match-result");
    }

    @Test
    void withoutWebhookUrlTheHetznerAddressStays_REQ_051_06() throws IOException {
        assertThat(webhookUrl(Map.of()))
                .isEqualTo("http://backend.ranked.bowspleef.net:3000/internal/match-result");
    }
}
