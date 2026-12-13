package com.sprintel.main;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * Application entry point.
 *
 * <p>Swagger/OpenAPI documentation is provided by springdoc-openapi
 * (org.springdoc:springdoc-openapi-starter-webmvc-ui) using its defaults, so the former
 * Springfox {@code @EnableSwagger2}, {@code Docket} and {@code UiConfiguration} beans have
 * been removed.</p>
 *
 * <p>The {@code RestTemplate} bean and its timeouts live in
 * {@code com.sprintel.main.config.RestTemplateConfig} / {@code HttpClientTimeouts}; this
 * class only bootstraps the context.</p>
 */
@SpringBootApplication
@EnableFeignClients
@ConfigurationPropertiesScan
public class HandlerApplication {

	/** Externalized application/API version (see application.yaml: app.version). */
	private final String version;

	public HandlerApplication(@Value("${app.version:1.0.0}") String version) {
		this.version = version;
	}

	public String getVersion() {
		return version;
	}

	public static void main(String[] args) {
		SpringApplication.run(HandlerApplication.class, args);
	}

}
