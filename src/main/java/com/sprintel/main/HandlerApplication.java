package com.sprintel.main;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Application entry point.
 *
 * <p>Swagger/OpenAPI documentation is provided by springdoc-openapi
 * (org.springdoc:springdoc-openapi-starter-webmvc-ui) using its defaults, so the former Springfox
 * {@code @EnableSwagger2}, {@code Docket} and {@code UiConfiguration} beans have been removed.
 *
 * <p>The {@code RestClient} bean and its timeouts live in {@code
 * com.sprintel.main.config.RestClientConfig} / {@code HttpClientTimeouts}; this class only
 * bootstraps the context.
 *
 * <p>{@code @EnableFeignClients} was removed together with {@code spring-cloud-starter-openfeign}:
 * the project declares no {@code @FeignClient} interface, so the annotation had nothing to
 * register.
 */
@SpringBootApplication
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
