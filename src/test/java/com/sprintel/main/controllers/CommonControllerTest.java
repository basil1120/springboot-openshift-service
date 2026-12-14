package com.sprintel.main.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintel.main.controllers.CommonController.MicroserviceProperties;
import com.sprintel.main.entities.Status;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Unit tests for {@link CommonController} against a mocked {@link RestClient} chain.
 *
 * <p>The controller performs its exchange through {@code
 * restClient.get().uri(...).exchange(ExchangeFunction)}; the tests therefore stub the fluent chain
 * and drive the exchange callback with a real {@link
 * org.springframework.http.client.ClientHttpResponse} so the status handling and the empty-body
 * contract are exercised, not just bean existence.
 */
@ExtendWith(MockitoExtension.class)
class CommonControllerTest {

    /** Pinned instant: assertions on statusDateTime do not depend on the wall clock. */
    private static final Instant FIXED_INSTANT = Instant.parse("2024-01-01T00:00:00Z");

    private static final String DEPARTMENT_URL = "http://department-test:8080";

    @Mock private RestClient restClient;

    @Mock private RestClient.RequestHeadersUriSpec<?> getSpec;

    @Mock private RestClient.RequestHeadersSpec<?> requestSpec;

    /** Executes the controller's exchange callback against an in-memory response. */
    @SuppressWarnings("unchecked")
    private void stubDownstream(HttpStatusCode status, String jsonBody) {
        when(restClient.get()).thenReturn((RestClient.RequestHeadersUriSpec) getSpec);
        when(getSpec.uri(anyString())).thenReturn((RestClient.RequestHeadersSpec) requestSpec);
        when(requestSpec.exchange(any()))
                .thenAnswer(
                        invocation -> {
                            RestClient.RequestHeadersSpec.ExchangeFunction<ResponseEntity<Status>>
                                    exchange = invocation.getArgument(0);
                            MockClientHttpResponse response =
                                    new MockClientHttpResponse(
                                            jsonBody == null
                                                    ? new byte[0]
                                                    : jsonBody.getBytes(StandardCharsets.UTF_8),
                                            status);
                            return exchange.exchange(
                                    null, ConvertibleResponses.convertible(response));
                        });
    }

    private CommonController controller;

    @BeforeEach
    void setUp() {
        MicroserviceProperties microservices = new MicroserviceProperties();
        microservices.getDepartment().setUrl(DEPARTMENT_URL);

        // the Spring-managed ObjectMapper and the app.version value are injected through the
        // constructor instead of being set reflectively, so renaming the field cannot break this
        // test. The Clock is pinned so payload timestamps are deterministic and TZ-independent.
        controller =
                new CommonController(
                        restClient,
                        new ObjectMapper(),
                        microservices,
                        "1.0.0-test",
                        Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC));
    }

    @Test
    void getAppStatusReturnsSuccessPayload() {
        ResponseEntity<Status> result = controller.getAppStatus();

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getStatusCode())
                .isEqualTo(CommonController.STATUS_CODE_SUCCESS);
        assertThat(result.getBody().getStatusDescription()).isEqualTo("Success");
        assertThat(result.getBody().getStatusVersion()).isEqualTo("1.0.0-test");
        // Clock is pinned to 2024-01-01T00:00:00Z, independent of the machine's time zone
        assertThat(result.getBody().getStatusDateTime()).isEqualTo("2024-01-01 00:00:00");
        // GET /status must not touch the downstream service
        verifyNoMoreInteractions(restClient);
    }

    @Test
    void postAppStatusMapsSuccessfulDownstreamCall() {
        stubDownstream(HttpStatus.OK, "{\"statusCode\":\"000\"}");

        ResponseEntity<Status> result = controller.postAppStatus();

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        // business codes are "000" (success) / "500" (failure); HTTP status carries the outcome
        assertThat(result.getBody().getStatusCode())
                .isEqualTo(CommonController.STATUS_CODE_SUCCESS);
        assertThat(result.getBody().getStatusDescription()).isEqualTo("Success");
        assertThat(result.getBody().getStatusVersion()).isEqualTo("1.0.0-test");
        assertThat(result.getBody().getStatusDateTime()).isEqualTo("2024-01-01 00:00:00");
    }

    @Test
    void postAppStatusMapsAny2xxDownstreamCallWithBody() {
        stubDownstream(HttpStatus.CREATED, "{\"statusCode\":\"777\"}");

        ResponseEntity<Status> result = controller.postAppStatus();

        // every 2xx *with* a payload is a success, the downstream business code is not echoed
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody().getStatusCode())
                .isEqualTo(CommonController.STATUS_CODE_SUCCESS);
    }

    @Test
    void postAppStatusMaps2xxWithoutBodyToBadGateway() {
        stubDownstream(HttpStatus.NO_CONTENT, null);

        ResponseEntity<Status> result = controller.postAppStatus();

        // 204 carries no downstream payload: per the controller contract a 2xx with no payload
        // maps to 502 Bad Gateway, never to a 200 (see postAppStatus Javadoc)
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(result.getBody().getStatusCode())
                .isEqualTo(CommonController.STATUS_CODE_FAILURE);
        assertThat(result.getBody().getStatusDescription()).isEqualTo("Failed");
    }

    @Test
    void postAppStatusCallsTheDepartmentEndpoint() {
        stubDownstream(HttpStatus.OK, "{\"statusCode\":\"000\"}");

        controller.postAppStatus();

        ArgumentCaptor<String> uri = ArgumentCaptor.forClass(String.class);
        verify(getSpec).uri(uri.capture());
        assertThat(uri.getValue()).isEqualTo(DEPARTMENT_URL + "/status");
    }

    @Test
    void postAppStatusPropagatesDownstreamFailure() {
        when(restClient.get()).thenReturn((RestClient.RequestHeadersUriSpec) getSpec);
        when(getSpec.uri(anyString())).thenReturn((RestClient.RequestHeadersSpec) requestSpec);
        when(requestSpec.exchange(any()))
                .thenThrow(new ResourceAccessException("connection refused"));

        // errors are not swallowed into a 200 response; they are mapped by the exception handler
        assertThatThrownBy(() -> controller.postAppStatus())
                .isInstanceOf(ResourceAccessException.class);
    }

    @Test
    void exceptionHandlerMapsDownstreamFailureTo500() {
        ResponseEntity<Status> result =
                controller.handleDownstreamFailure(
                        new ResourceAccessException("connection refused"));

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result.getBody().getStatusCode())
                .isEqualTo(CommonController.STATUS_CODE_FAILURE);
        assertThat(result.getBody().getStatusDescription()).isEqualTo("Failed");
    }

    @Test
    void exceptionHandlerMapsDownstream5xxToTheSame5xx() {
        RestClientResponseException ex =
                new RestClientResponseException(
                        "downstream failed",
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Service Unavailable",
                        null,
                        null,
                        null);

        ResponseEntity<Status> result = controller.handleDownstreamStatus(ex);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(result.getBody().getStatusCode()).isEqualTo("500");
        assertThat(result.getBody().getStatusDescription()).isEqualTo("Failed");
    }

    @Test
    void exceptionHandlerMapsDownstream4xxToBadGateway() {
        RestClientResponseException ex =
                new RestClientResponseException(
                        "downstream 404", HttpStatus.NOT_FOUND, "Not Found", null, null, null);

        ResponseEntity<Status> result = controller.handleDownstreamStatus(ex);

        // a client-side downstream error is not forwarded: the gateway reports 502
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(result.getBody().getStatusCode()).isEqualTo("500");
    }

    @Test
    void exceptionHandlerMapsUnknownStatusCodeToBadGateway() {
        RestClientResponseException ex =
                new RestClientResponseException("downstream 599", 599, "Unknown", null, null, null);

        ResponseEntity<Status> result = controller.handleDownstreamStatus(ex);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void exchangeUsesGetAndTypedBodyConversion() {
        // guards the RestClient API surface used by the controller: a GET exchange whose handler
        // captures the raw status and converts the body to Status.class
        stubDownstream(HttpStatus.OK, "{\"statusCode\":\"000\",\"statusDescription\":\"Success\"}");

        ResponseEntity<Status> result = controller.postAppStatus();

        assertThat(result.getBody()).isInstanceOf(Status.class);
        assertThat(result.getBody().getStatusDescription()).isEqualTo("Success");
    }

    @Test
    void serializationFailureDuringLoggingIsSwallowed() throws Exception {
        // logPayload is best-effort: a JsonProcessingException when writing the structured log
        // line must not fail the request, so the catch branch and its warn line are covered.
        ObjectMapper failingMapper = org.mockito.Mockito.mock(ObjectMapper.class);
        when(failingMapper.writeValueAsString(any(Status.class)))
                .thenThrow(new JsonMappingException("serialization failed"));

        MicroserviceProperties microservices = new MicroserviceProperties();
        microservices.getDepartment().setUrl(DEPARTMENT_URL);

        CommonController controllerWithFailingMapper =
                new CommonController(
                        restClient,
                        failingMapper,
                        microservices,
                        "1.0.0-test",
                        Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC));

        ResponseEntity<Status> result = controllerWithFailingMapper.getAppStatus();

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getStatusCode())
                .isEqualTo(CommonController.STATUS_CODE_SUCCESS);
    }
}
