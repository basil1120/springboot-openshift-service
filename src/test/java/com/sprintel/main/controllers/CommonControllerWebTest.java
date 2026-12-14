package com.sprintel.main.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.sprintel.main.config.ClockConfig;
import com.sprintel.main.controllers.CommonController.MicroserviceProperties;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

@WebMvcTest(
        controllers = CommonController.class,
        properties = {
            "microservices.department.url=http://department-test:8080",
            "app.version=1.0.0-test",
            "app.cors.allowed-origins=http://localhost:3000"
        })
// @WebMvcTest does not pick up @ConfigurationPropertiesScan from HandlerApplication, so the
// properties bean CommonController depends on must be enabled explicitly in the slice.
@EnableConfigurationProperties(MicroserviceProperties.class)
// The controller also requires a java.time.Clock bean, which @WebMvcTest does not scan from the
// application's ClockConfig; import it explicitly so the slice context can start.
@Import(ClockConfig.class)
@ActiveProfiles("test")
class CommonControllerWebTest {

    @Autowired private MockMvc mockMvc;

    // Boot 3.4: @MockBean is deprecated, use @MockitoBean
    // (org.springframework.test.context.bean.override.mockito.MockitoBean).
    // RestClient (not RestTemplate) is the client stack injected into CommonController.
    @MockitoBean private RestClient restClient;

    @MockitoBean private RestClient.RequestHeadersUriSpec<?> getSpec;

    @MockitoBean private RestClient.RequestHeadersSpec<?> requestSpec;

    /**
     * Stubs the {@code restClient.get().uri(...).exchange(...)} chain and lets the controller's own
     * exchange callback run against an in-memory response, so the HTTP status mapping (200 / 502 /
     * 500) is verified end-to-end through MockMvc.
     */
    @SuppressWarnings("unchecked")
    private void stubDownstream(HttpStatusCode status, String jsonBody) {
        when(restClient.get()).thenReturn((RestClient.RequestHeadersUriSpec) getSpec);
        when(getSpec.uri(anyString())).thenReturn((RestClient.RequestHeadersSpec) requestSpec);
        when(requestSpec.exchange(any()))
                .thenAnswer(
                        invocation -> {
                            RestClient.RequestHeadersSpec.ExchangeFunction<?> exchange =
                                    invocation.getArgument(0);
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

    @Test
    void getStatusEndpointReturnsJson() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/status"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.statusCode").value("000"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.statusDescription").value("Success"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.statusVersion").value("1.0.0-test"));
    }

    @Test
    void postStatusEndpointReturnsJson() throws Exception {
        stubDownstream(HttpStatus.OK, "{\"statusCode\":\"000\"}");

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/status"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.statusCode").value("000"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.statusDescription").value("Success"));
    }

    @Test
    void postStatusMapsEmpty2xxDownstreamToBadGateway() throws Exception {
        stubDownstream(HttpStatus.NO_CONTENT, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/status"))
                .andExpect(MockMvcResultMatchers.status().isBadGateway())
                .andExpect(MockMvcResultMatchers.jsonPath("$.statusDescription").value("Failed"));
    }

    @Test
    void postStatusMapsDownstreamFailureTo500() throws Exception {
        when(restClient.get()).thenReturn((RestClient.RequestHeadersUriSpec) getSpec);
        when(getSpec.uri(anyString())).thenReturn((RestClient.RequestHeadersSpec) requestSpec);
        when(requestSpec.exchange(any()))
                .thenThrow(new ResourceAccessException("connection refused"));
        // no more 200-with-empty-body: downstream failures surface as 5xx
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/status"))
                .andExpect(MockMvcResultMatchers.status().isInternalServerError())
                .andExpect(MockMvcResultMatchers.jsonPath("$.statusCode").value("500"));
    }
}
