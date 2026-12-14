package com.sprintel.main.controllers;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintel.main.entities.Status;
import java.time.Clock;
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
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@RestController
@RequestMapping("/api/v1")
@CrossOrigin(origins = "${app.cors.allowed-origins}")
public class CommonController {

    private static final Logger logger = LoggerFactory.getLogger(CommonController.class);

    /**
     * Timestamp format of the status payload. Immutable and thread-safe, but held per instance (as
     * Spring's shared singleton {@code DateTimeFormatter}) instead of in mutable static state.
     */
    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Business status code reported for a fully successful exchange. Business codes live in the
     * payload only ({@code statusCode}); the HTTP status is decided strictly by the outcome of the
     * downstream call, so the two can no longer contradict each other.
     */
    static final String STATUS_CODE_SUCCESS = "000";

    /** Business status code reported when the downstream call did not produce a payload. */
    static final String STATUS_CODE_FAILURE = "500";

    /** Downstream department service base URL, bound from microservices.department.url. */
    private final MicroserviceProperties microservices;

    /** Shared, Spring-managed ObjectMapper (same configuration as the HTTP message converters). */
    private final ObjectMapper objectMapper;

    /**
     * Externalized API version (application.yaml: {@code app.version}). Constructor-injected rather
     * than field-injected so the value is immutable and tests can supply it without reflection.
     */
    private final String version;

    private final RestClient restClient;

    /**
     * Time source for every timestamp in the payload. Injected ({@link ClockConfig} provides {@link
     * Clock#systemDefaultZone()}) so tests can pin the instant and the zone instead of depending on
     * the wall clock and the machine's default time zone.
     */
    private final Clock clock;

    /** Zone-aware formatter derived from the injected {@link Clock}. */
    private final DateTimeFormatter dtf;

    public CommonController(
            RestClient restClient,
            ObjectMapper objectMapper,
            MicroserviceProperties microservices,
            @Value("${app.version:1.0.0}") String version,
            Clock clock) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
        this.microservices = microservices;
        this.version = version;
        this.clock = clock;
        this.dtf = TIMESTAMP_FORMAT.withZone(clock.getZone());
    }

    /** Current local date/time taken from the injected {@link Clock} (never {@code now()}). */
    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    @GetMapping("/status")
    public ResponseEntity<Status> getAppStatus() {
        LocalDateTime now = now();
        Status status = buildStatus(STATUS_CODE_SUCCESS, "Success", now);
        logPayload(now, status);
        return ResponseEntity.ok(status);
    }

    /**
     * Calls the department service and maps its outcome explicitly.
     *
     * <p>{@link RestClient} (Spring Framework 6.1+, the recommended replacement for the
     * maintenance-mode {@code org.springframework.web.client.RestTemplate}) forgets the response
     * status before the body is examined, so the status is captured inside the exchange handler
     * instead of being read back from a {@code ResponseEntity}. {@code retrieve()}/{@code
     * toEntity()} would collapse an empty 2xx body into {@code null} and lose the "success status
     * without payload" case, which this endpoint must report as a gateway failure.
     *
     * <ul>
     *   <li>2xx <em>with</em> a payload (200, 201, ...) → {@code 200 OK}, {@code statusCode=000}
     *   <li>2xx <em>without</em> a payload (typically {@code 204 No Content}) → {@code 502 Bad
     *       Gateway}, {@code statusCode=500 Failed}: the documented contract for a downstream that
     *       answers successfully but reports nothing
     *   <li>non-2xx answered by the downstream → status preserved ({@code 503} for {@code 503},
     *       ...), see {@link #handleDownstreamStatus(RestClientResponseException)}
     *   <li>no answer at all (connection refused, timeout) → {@code 500}, see {@link
     *       #handleDownstreamFailure(RestClientException)}
     * </ul>
     */
    @PostMapping(
            path = "/status",
            produces = {"application/json"})
    public ResponseEntity<Status> postAppStatus() {
        LocalDateTime now = now();

        ResponseEntity<Status> response =
                restClient
                        .get()
                        .uri(microservices.getDepartment().getUrl() + "/status")
                        .exchange(
                                (request, responseStream) ->
                                        ResponseEntity.status(responseStream.getStatusCode())
                                                .body(responseStream.bodyTo(Status.class)));

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            Status status = buildStatus(STATUS_CODE_SUCCESS, "Success", now);
            logPayload(now, status);
            return ResponseEntity.ok(status);
        }

        // 2xx without a body: explicit, documented gateway failure instead of an implicit one.
        logger.warn(
                "Downstream [{}] answered {} without a body; reporting 502",
                microservices.getDepartment().getUrl(),
                response.getStatusCode());
        return gatewayFailure(now);
    }

    /**
     * Maps a downstream call that failed at the HTTP level to the same status code it returned
     * (clamped to {@code 5xx}), instead of collapsing every upstream error into {@code 500}.
     */
    @ExceptionHandler(RestClientResponseException.class)
    public ResponseEntity<Status> handleDownstreamStatus(RestClientResponseException ex) {
        LocalDateTime now = now();
        HttpStatus mapped = HttpStatus.resolve(ex.getStatusCode().value());
        HttpStatus upstream =
                (mapped != null && mapped.is5xxServerError()) ? mapped : HttpStatus.BAD_GATEWAY;
        logger.error(
                "Downstream call to [{}] answered {}: {}",
                microservices.getDepartment().getUrl(),
                ex.getStatusCode(),
                ex.getStatusText());
        return failure(upstream, now);
    }

    /**
     * Maps a downstream call that produced no HTTP answer at all (connection refused, timeout) to
     * HTTP {@code 500} with a failure payload, so the caller never receives a 200 for an
     * unsuccessful request.
     */
    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<Status> handleDownstreamFailure(RestClientException ex) {
        LocalDateTime now = now();
        logger.error(
                "Downstream call to [{}] failed: {}",
                microservices.getDepartment().getUrl(),
                ex.getMessage());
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
            logger.info(
                    "SpringBoot+OpenShit:::RequestDateTime[{}]:::Payload[{}]",
                    dtf.format(now),
                    responseAsJson);
        } catch (JsonProcessingException e) {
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
