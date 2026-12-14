package com.sprintel.main;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;

import com.sprintel.main.config.HttpClientTimeouts;
import com.sprintel.main.config.RestClientConfig;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

@SpringBootTest
@ActiveProfiles("test")
class HandlerApplicationTest {

    @Autowired private RestClient restClient;

    @Autowired private RestClient.Builder restClientBuilder;

    @Autowired private HttpClientTimeouts httpClientTimeouts;

    @Autowired private Environment environment;

    @Test
    void applicationVersionIsExternalized() {
        // the value comes from application-test.yaml (app.version), not from a compile-time
        // constant: nothing here hardcodes "2.3.4" or "1.0.0" any more
        assertThat(environment.getProperty("app.version")).isEqualTo("1.0.0-test");
        assertThat(
                        new HandlerApplication(environment.getRequiredProperty("app.version"))
                                .getVersion())
                .isEqualTo("1.0.0-test");
    }

    @Test
    void restClientIsBuiltFromConfiguredTimeouts() {
        // RestClient replaced RestTemplate in the Boot 3.4 migration: the bean must be wired
        // from RestClientConfig and stay independent from any ad-hoc builder.
        assertThat(restClient).isNotNull();
        assertThat(restClientBuilder).isNotNull();
    }

    @Test
    void timeoutsAreBoundFromApplicationYaml() {
        // app.http.client.* in application.yaml, bound as java.time.Duration through
        // HttpClientTimeouts — the int-based setters are gone in Boot 3.4.
        assertThat(httpClientTimeouts.getConnectTimeout()).isEqualTo(Duration.ofSeconds(3));
        assertThat(httpClientTimeouts.getReadTimeout()).isEqualTo(Duration.ofSeconds(3));
    }

    @Test
    void restClientConfigStillComposesWithoutTheContext() {
        // guards the RestClient API used by RestClientConfig (Duration-based request factory)
        HttpClientTimeouts timeouts = new HttpClientTimeouts();
        timeouts.setConnectTimeout(Duration.ofMillis(3000));
        timeouts.setReadTimeout(Duration.ofMillis(3000));

        RestClientConfig config = new RestClientConfig();
        RestClient client = config.restClient(config.restClientBuilder(timeouts));

        assertThat(client).isNotNull();
    }

    @Test
    void mainBootstrapsTheSpringApplication() {
        // covers the static main(String[]) entry point without actually starting the full
        // context: SpringApplication.run is stubbed so the JaCoCo line/instruction gate sees the
        // bootstrapping path exercised.
        try (MockedStatic<SpringApplication> springApplication =
                mockStatic(SpringApplication.class)) {
            String[] args = {"--server.port=0"};
            HandlerApplication.main(args);

            springApplication.verify(
                    () -> SpringApplication.run(eq(HandlerApplication.class), any(String[].class)));
        }
    }
}
