package net.bowspleef.ranked.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The API's public address (spec 067, REQ-067-12), from {@code API_PUBLIC_BASE_URL}: the base of the absolute URLs
 * of the match stats schemas written in a season export. Required: the API refuses to start without it.
 */
@ConfigurationProperties(prefix = "api")
public record PublicApiProperties(String publicBaseUrl) {

    public PublicApiProperties {
        if (publicBaseUrl == null || publicBaseUrl.isBlank()) {
            throw new IllegalStateException("api.public-base-url (API_PUBLIC_BASE_URL) is required: the API's public address");
        }
        publicBaseUrl = publicBaseUrl.strip().replaceAll("/+$", "");
    }
}
