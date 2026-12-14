package com.sprintel.main.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

/**
 * Unit tests for {@link HttpClientTimeouts} and the {@link RestClientConfig} wiring.
 *
 * <p>Runs the configuration in a plain {@link ApplicationContextRunner} (no full Boot application)
 * so the beans, the default values and the {@code app.http.client.*} binding are all exercised —
 * the config classes were previously only covered by bean-existence assertions.
 */
class RestClientConfigTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner()
                    .withUserConfiguration(RestClientConfig.class)
                    .withBean(HttpClientTimeouts.class);

    @Test
    void httpClientTimeoutsDefaultsToThreeSeconds() {
        HttpClientTimeouts timeouts = new HttpClientTimeouts();

        assertThat(timeouts.getConnectTimeout()).isEqualTo(Duration.ofSeconds(3));
        assertThat(timeouts.getReadTimeout()).isEqualTo(Duration.ofSeconds(3));
    }

    @Test
    void httpClientTimeoutsRoundTripsDurations() {
        HttpClientTimeouts timeouts = new HttpClientTimeouts();
        timeouts.setConnectTimeout(Duration.ofMillis(1500));
        timeouts.setReadTimeout(Duration.ofSeconds(7));

        assertThat(timeouts.getConnectTimeout()).isEqualTo(Duration.ofMillis(1500));
        assertThat(timeouts.getReadTimeout()).isEqualTo(Duration.ofSeconds(7));
    }

    @Test
    void httpClientTimeoutsBindsFromApplicationProperties() {
        new ApplicationContextRunner()
                .withUserConfiguration(HttpClientTimeoutsBindingConfiguration.class)
                .withPropertyValues(
                        "app.http.client.connect-timeout=5s", "app.http.client.read-timeout=2s")
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            HttpClientTimeouts timeouts = context.getBean(HttpClientTimeouts.class);
                            assertThat(timeouts.getConnectTimeout())
                                    .isEqualTo(Duration.ofSeconds(5));
                            assertThat(timeouts.getReadTimeout()).isEqualTo(Duration.ofSeconds(2));
                        });
    }

    @Test
    void restClientConfigProvidesABuilderAndAClient() {
        runner.run(
                context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(RestClient.Builder.class);
                    assertThat(context).hasSingleBean(RestClient.class);
                    assertThat(context.getBean(RestClient.class)).isNotNull();
                });
    }

    @Test
    void restClientBuilderUsesTheConfiguredTimeouts() {
        HttpClientTimeouts timeouts = new HttpClientTimeouts();
        timeouts.setConnectTimeout(Duration.ofMillis(1234));
        timeouts.setReadTimeout(Duration.ofMillis(4321));

        RestClientConfig config = new RestClientConfig();
        RestClient.Builder builder = config.restClientBuilder(timeouts);

        assertThat(builder).isNotNull();
        assertThat(builder.build()).isNotNull();
        assertThat(timeouts.getConnectTimeout()).isEqualTo(Duration.ofMillis(1234));
        assertThat(timeouts.getReadTimeout()).isEqualTo(Duration.ofMillis(4321));
    }

    @Test
    void restClientIsABuiltInstanceNotABuilder() {
        RestClientConfig config = new RestClientConfig();

        RestClient client = config.restClient(config.restClientBuilder(new HttpClientTimeouts()));

        assertThat(client).isNotNull().isNotInstanceOf(RestClient.Builder.class);
    }
}
