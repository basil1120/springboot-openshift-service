package com.sprintel.main;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestTemplate;

@SpringBootTest
@ActiveProfiles("test")
class HandlerApplicationTest {

	@Test
	void contextLoads() {
		// context startup is the assertion
	}

	@Test
	void applicationVersionIsExternalized() {
		HandlerApplication application = new HandlerApplication("2.3.4");
		assertThat(application.getVersion()).isEqualTo("2.3.4");
	}

	@Test
	void restTemplateIsBuiltFromBuilder() {
		RestTemplate restTemplate = new HandlerApplication("1.0.0").restTemplate(new RestTemplateBuilder());

		assertThat(restTemplate).isNotNull();
		assertThat(restTemplate.getRequestFactory()).isNotNull();
	}

	@Test
	void durationBasedTimeoutConfigurationIsSupported() {
		// compile-time guard: the int-based setConnectTimeout/setReadTimeout APIs are gone in Boot 3.4
		RestTemplate restTemplate = new RestTemplateBuilder()
				.setConnectTimeout(Duration.ofMillis(3000))
				.setReadTimeout(Duration.ofMillis(3000))
				.build();

		assertThat(restTemplate).isNotNull();
	}

}
