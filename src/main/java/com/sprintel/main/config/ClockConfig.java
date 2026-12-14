package com.sprintel.main.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Time source for the application.
 *
 * <p>Exposes a {@link Clock} bean so timestamping components (e.g. {@code
 * com.sprintel.main.controllers.CommonController}) never call {@code LocalDateTime.now()} directly.
 * Tests can replace this bean with {@link Clock#fixed} to get deterministic, time-zone independent
 * payloads.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
