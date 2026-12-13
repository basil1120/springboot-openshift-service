package com.sprintel.main.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/**
 * {@link RestTemplate} wiring, moved out of the {@code @SpringBootApplication} class so the
 * application class only bootstraps the context and the HTTP client can be composed in tests
 * without starting the whole application.
 *
 * <p>Timeouts come from {@link HttpClientTimeouts} (application.yaml:
 * {@code app.http.client.connect-timeout / read-timeout}) instead of being hard-coded, and the
 * duration-based setters are used because the int-based overloads were removed in Boot 3.4.</p>
 */
@Configuration(proxyBeanMethods = false)
public class RestTemplateConfig {

	@Bean
	public RestTemplate restTemplate(RestTemplateBuilder builder, HttpClientTimeouts timeouts) {
		return builder
				.connectTimeout(timeouts.getConnectTimeout())
				.readTimeout(timeouts.getReadTimeout())
				.build();
	}

}
