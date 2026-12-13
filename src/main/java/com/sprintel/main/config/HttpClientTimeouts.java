package com.sprintel.main.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Single source of truth for every outbound HTTP timeout.
 *
 * <p>Bound from {@code app.http.client.*} (see application.yaml). The same values feed the
 * {@link RestTemplateConfig RestTemplate} and the OpenFeign client defaults
 * ({@code spring.cloud.openfeign.client.config.default.connect-timeout/read-timeout}), so the
 * two client stacks can never drift apart.</p>
 */
@ConfigurationProperties(prefix = "app.http.client")
public class HttpClientTimeouts {

	/** Connect timeout of outbound HTTP calls (RestTemplate and OpenFeign alike). */
	private Duration connectTimeout = Duration.ofSeconds(3);

	/** Read timeout of outbound HTTP calls (RestTemplate and OpenFeign alike). */
	private Duration readTimeout = Duration.ofSeconds(3);

	public Duration getConnectTimeout() {
		return connectTimeout;
	}

	public void setConnectTimeout(Duration connectTimeout) {
		this.connectTimeout = connectTimeout;
	}

	public Duration getReadTimeout() {
		return readTimeout;
	}

	public void setReadTimeout(Duration readTimeout) {
		this.readTimeout = readTimeout;
	}

}
