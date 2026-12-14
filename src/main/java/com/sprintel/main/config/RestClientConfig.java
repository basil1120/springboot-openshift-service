package com.sprintel.main.config;

import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * {@link RestClient} wiring, moved out of the {@code @SpringBootApplication} class so the
 * application class only bootstraps the context and the HTTP client can be composed in tests
 * without starting the whole application.
 *
 * <p>{@code RestClient} is the synchronous, fluent HTTP client introduced in Spring Framework 6.1
 * and recommended in place of {@code RestTemplate} (maintenance mode since 6.1) for Spring Boot 3.4
 * applications. The client is built through {@link RestClient#builder()} and a Boot-managed {@code
 * ClientHttpRequestFactory}.
 *
 * <p>Timeouts come from {@link HttpClientTimeouts} (application.yaml: {@code
 * app.http.client.connect-timeout / read-timeout}) instead of being hard-coded. They are supplied
 * as {@link java.time.Duration} values via {@link ClientHttpRequestFactorySettings}, because the
 * int-based setters were removed in Boot 3.4; the millisecond values are derived by the request
 * factory from those durations.
 */
@Configuration(proxyBeanMethods = false)
public class RestClientConfig {

    /**
     * Single shared {@link RestClient.Builder}. Beans that need a dedicated client (different base
     * URL, interceptors, …) should inject this builder instead of creating their own, so the
     * timeout configuration is never bypassed.
     */
    @Bean
    public RestClient.Builder restClientBuilder(HttpClientTimeouts timeouts) {
        ClientHttpRequestFactorySettings settings =
                ClientHttpRequestFactorySettings.DEFAULTS
                        .withConnectTimeout(timeouts.getConnectTimeout())
                        .withReadTimeout(timeouts.getReadTimeout());
        return RestClient.builder().requestFactory(ClientHttpRequestFactories.get(settings));
    }

    /**
     * Ready-to-use {@link RestClient} for the service host. Same bean name ({@code restClient})
     * convention as the former {@code restTemplate} bean; controllers inject it directly.
     */
    @Bean
    public RestClient restClient(RestClient.Builder restClientBuilder) {
        return restClientBuilder.build();
    }
}
