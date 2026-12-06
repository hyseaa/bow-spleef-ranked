package net.bowspleef.ranked.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec 067, REQ-067-12: the API's public address is required and is the base of the schema URLs. */
class PublicApiPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(PublicApiProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    void withoutTheAddressTheApiRefusesToStart_REQ_067_12() {
        runner.run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("api.public-base-url=  ").run(context -> assertThat(context).hasFailed());
    }

    @Test
    void theAddressIsKeptWithoutItsTrailingSlash_REQ_067_12() {
        runner.withPropertyValues("api.public-base-url=http://backend.example:8085/")
                .run(context -> assertThat(context.getBean(PublicApiProperties.class).publicBaseUrl())
                        .isEqualTo("http://backend.example:8085"));
    }
}
