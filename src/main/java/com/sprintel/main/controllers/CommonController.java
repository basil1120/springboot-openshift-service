package com.sprintel.main.controllers;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintel.main.entities.Status;

@RestController
@RequestMapping("/api/v1")
@CrossOrigin(origins = "${app.cors.allowed-origins}")
public class CommonController {

	private static final Logger logger = LoggerFactory.getLogger(CommonController.class);
	private static final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	/**
	 * Business status code reported for a fully successful exchange. Business codes live in the
	 * payload only ({@code statusCode}); the HTTP status is decided strictly by the outcome of
	 * the downstream call, so the two can no longer contradict each other.
	 */
	static final String STATUS_CODE_SUCCESS = "000";

	/** Business status code reported when the downstream call did not produce a payload. */
	static final String STATUS_CODE_FAILURE = "500";

	/** Downstream department service base URL, bound from microservices.department.url. */
	private final MicroserviceProperties microservices;

	/** Shared, Spring-managed ObjectMapper (same configuration as the HTTP message converters). */
	private final ObjectMapper objectMapper;

	@Value("${app.version:1.0.0}")
	private String version;

	private final RestTemplate restTemplate;

	public CommonController(RestTemplate restTemplate, ObjectMapper objectMapper,
			MicroserviceProperties microservices) {
		this.restTemplate = restTemplate;
		this.objectMapper = objectMapper;
		this.microservices = microservices;
	}

	@GetMapping("/status")
	public ResponseEntity<Status> getAppStatus() {
		LocalDateTime now = LocalDateTime.now();
		Status status = buildStatus(STATUS_CODE_SUCCESS, "Success", now);
		logPayload(now, status);
		return ResponseEntity.ok(status);
	}

	/**
	 * Calls the department service and maps its outcome explicitly:
	 *
	 * <ul>
	 * <li>2xx <em>with</em> a payload (200, 201, ...) → {@code 200 OK}, {@code statusCode=000}</li>
	 * <li>2xx <em>without</em> a payload (typically {@code 204 No Content}) → {@code 502 Bad
	 * Gateway}, {@code statusCode=500 Failed}: the documented contract for a downstream that
	 * answers successfully but reports nothing</li>
	 * <li>non-2xx answered by the downstream → status preserved ({@code 503} for
	 * {@code 503}, ...), see {@link #handleDownstreamStatus(RestClientResponseException)}</li>
	 * <li>no answer at all (connection refused, timeout) → {@code 500}, see
	 * {@link #handleDownstreamFailure(RestClientException)}</li>
	 * </ul>
	 */
	@PostMapping(path = "/status", produces = { "application/json" })
	public ResponseEntity<Status> postAppStatus() {
		LocalDateTime now = LocalDateTime.now();

		ResponseEntity<Status> response = restTemplate.getForEntity(
				microservices.getDepartment().getUrl() + "/status", Status.class);

		if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
			Status status = buildStatus(STATUS_CODE_SUCCESS, "Success", now);
			logPayload(now, status);
			return ResponseEntity.ok(status);
		}

		// 2xx without a body: explicit, documented gateway failure instead of an implicit one.
		logger.warn("Downstream [{}] answered {} without a body; reporting 502",
				microservices.getDepartment().getUrl(), response.getStatusCode());
		return gatewayFailure(now);
	}

	/**
	 * Maps a downstream call that failed at the HTTP level to the same status code it returned
	 * (clamped to {@code 5xx}), instead of collapsing every upstream error into {@code 500}.
	 */
	@ExceptionHandler(RestClientResponseException.class)
	public ResponseEntity<Status> handleDownstreamStatus(RestClientResponseException ex) {
		LocalDateTime now = LocalDateTime.now();
		HttpStatus mapped = HttpStatus.resolve(ex.getStatusCode().value());
		HttpStatus upstream = (mapped != null && mapped.is5xxServerError()) ? mapped : HttpStatus.BAD_GATEWAY;
		logger.error("Downstream call to [{}] answered {}: {}",
				microservices.getDepartment().getUrl(), ex.getStatusCode(), ex.getStatusText());
		return failure(upstream, now);
	}

	/**
	 * Maps a downstream call that produced no HTTP answer at all (connection refused, timeout)
	 * to HTTP {@code 500} with a failure payload, so the caller never receives a 200 for an
	 * unsuccessful request.
	 */
	@ExceptionHandler(RestClientException.class)
	public ResponseEntity<Status> handleDownstreamFailure(RestClientException ex) {
		LocalDateTime now = LocalDateTime.now();
		logger.error("Downstream call to [{}] failed: {}", microservices.getDepartment().getUrl(), ex.getMessage());
		return failure(HttpStatus.INTERNAL_SERVER_ERROR, now);
	}

	private ResponseEntity<Status> gatewayFailure(LocalDateTime now) {
		return failure(HttpStatus.BAD_GATEWAY, now);
	}

	private ResponseEntity<Status> failure(HttpStatus httpStatus, LocalDateTime now) {
		Status status = buildStatus(STATUS_CODE_FAILURE, "Failed", now);
		logPayload(now, status);
		return ResponseEntity.status(httpStatus).body(status);
	}

	private Status buildStatus(String statusCode, String statusDescription, LocalDateTime now) {
		Status status = new Status();
		status.setStatusCode(statusCode);
		status.setStatusDescription(statusDescription);
		status.setStatusDateTime(dtf.format(now));
		status.setStatusVersion(version);
		return status;
	}

	/** Best-effort structured log line; a serialization problem must not fail the request. */
	private void logPayload(LocalDateTime now, Status status) {
		try {
			String responseAsJson = objectMapper.writeValueAsString(status);
			logger.info("SpringBoot+OpenShit:::RequestDateTime[{}]:::Payload[{}]", dtf.format(now), responseAsJson);
		}
		catch (JsonProcessingException e) {
			logger.warn("Unable to serialize status payload for logging: {}", e.getMessage());
		}
	}

	/** Configuration holder for downstream service base URLs. */
	@ConfigurationProperties(prefix = "microservices")
	public static class MicroserviceProperties {

		private final Service department = new Service();

		public Service getDepartment() {
			return department;
		}

		public static class Service {

			private String url;

			public String getUrl() {
				return url;
			}

			public void setUrl(String url) {
				this.url = url;
			}
		}
	}

}
