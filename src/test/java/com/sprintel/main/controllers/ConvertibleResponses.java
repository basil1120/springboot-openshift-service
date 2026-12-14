package com.sprintel.main.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestClient;

/**
 * Test helper: adapts a {@link ClientHttpResponse} (e.g. {@code MockClientHttpResponse}) to the
 * {@code ConvertibleClientHttpResponse} shape Spring Framework 6.2 requires for the {@code
 * RestClient} exchange callback. Body conversion is delegated to Jackson; an empty body maps to
 * {@code null}, matching the "2xx without a payload" contract the controller relies on.
 */
final class ConvertibleResponses {

    private ConvertibleResponses() {}

    static RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse convertible(
            ClientHttpResponse response) {
        return new RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse() {
            private final ObjectMapper mapper = new ObjectMapper();

            private byte[] readBody() {
                try {
                    return response.getBody().readAllBytes();
                } catch (IOException error) {
                    throw new IllegalStateException("Failed to read response body", error);
                }
            }

            @Override
            public <T> T bodyTo(Class<T> bodyType) {
                byte[] bytes = readBody();
                if (bytes.length == 0) {
                    return null;
                }
                try {
                    return mapper.readValue(bytes, bodyType);
                } catch (IOException error) {
                    throw new IllegalStateException("Failed to deserialize response body", error);
                }
            }

            @Override
            public <T> T bodyTo(ParameterizedTypeReference<T> bodyType) {
                byte[] bytes = readBody();
                if (bytes.length == 0) {
                    return null;
                }
                try {
                    return mapper.readValue(
                            bytes, mapper.getTypeFactory().constructType(bodyType.getType()));
                } catch (IOException error) {
                    throw new IllegalStateException("Failed to deserialize response body", error);
                }
            }

            @Override
            public HttpStatusCode getStatusCode() throws IOException {
                return response.getStatusCode();
            }

            @Override
            public String getStatusText() throws IOException {
                return response.getStatusText();
            }

            @Override
            public HttpHeaders getHeaders() {
                return response.getHeaders();
            }

            @Override
            public InputStream getBody() throws IOException {
                return new ByteArrayInputStream(readBody());
            }

            @Override
            public void close() {
                response.close();
            }
        };
    }
}
