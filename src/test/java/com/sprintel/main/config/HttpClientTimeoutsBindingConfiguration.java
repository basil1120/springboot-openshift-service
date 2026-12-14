package com.sprintel.main.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Enables {@link HttpClientTimeouts} binding in {@link RestClientConfigTest}.
 *
 * <p>Application.yaml itself is not loaded by {@link org.springframework.boot.test.context.runner.ApplicationContextRunner},
 * so the {@code app.http.client.*} keys are supplied as property values by the test.</p>
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(HttpClientTimeouts.class)
class HttpClientTimeoutsBindingConfiguration {

}
