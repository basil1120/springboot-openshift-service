package com.sprintel.main.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintel.main.controllers.CommonController.MicroserviceProperties;
import com.sprintel.main.entities.Status;

@ExtendWith(MockitoExtension.class)
class CommonControllerTest {

	@Mock
	private RestTemplate restTemplate;

	private CommonController controller;

	@BeforeEach
	void setUp() {
		MicroserviceProperties microservices = new MicroserviceProperties();
		microservices.getDepartment().setUrl("http://department-test:8080");

		// the Spring-managed ObjectMapper is injected instead of creating one per request
		controller = new CommonController(restTemplate, new ObjectMapper(), microservices);
		ReflectionTestUtils.setField(controller, "version", "1.0.0-test");
	}

	@Test
	void getAppStatusReturnsSuccessPayload() {
		ResponseEntity<Status> result = controller.getAppStatus();

		assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(result.getBody()).isNotNull();
		assertThat(result.getBody().getStatusCode()).isEqualTo("000");
		assertThat(result.getBody().getStatusDescription()).isEqualTo("Success");
		assertThat(result.getBody().getStatusVersion()).isEqualTo("1.0.0-test");
		assertThat(result.getBody().getStatusDateTime()).isNotBlank();
	}

	@Test
	void postAppStatusMapsSuccessfulDownstreamCall() {
		when(restTemplate.getForEntity(anyString(), eq(Status.class)))
				.thenReturn(ResponseEntity.ok(new Status()));

		ResponseEntity<Status> result = controller.postAppStatus();

		assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(result.getBody().getStatusCode()).isEqualTo("200");
		assertThat(result.getBody().getStatusDescription()).isEqualTo("Success");
	}

	@Test
	void postAppStatusMapsAny2xxDownstreamCall() {
		when(restTemplate.getForEntity(anyString(), eq(Status.class)))
				.thenReturn(ResponseEntity.status(HttpStatus.CREATED).build());

		ResponseEntity<Status> result = controller.postAppStatus();

		assertThat(result.getBody().getStatusCode()).isEqualTo("200");
		assertThat(result.getBody().getStatusDescription()).isEqualTo("Success");
	}

	@Test
	void postAppStatusMapsNon2xxDownstreamTo5xx() {
		when(restTemplate.getForEntity(anyString(), eq(Status.class)))
				.thenReturn(ResponseEntity.status(HttpStatus.NO_CONTENT).build());

		ResponseEntity<Status> result = controller.postAppStatus();

		assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
		assertThat(result.getBody().getStatusCode()).isEqualTo("500");
		assertThat(result.getBody().getStatusDescription()).isEqualTo("Failed");
	}

	@Test
	void postAppStatusPropagatesDownstreamException() {
		when(restTemplate.getForEntity(anyString(), eq(Status.class)))
				.thenThrow(new ResourceAccessException("connection refused"));

		// errors are no longer swallowed into a 200 response
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.postAppStatus())
				.isInstanceOf(ResourceAccessException.class);
	}

	@Test
	void exceptionHandlerMapsDownstreamFailureTo500() {
		ResponseEntity<Status> result = controller
				.handleDownstreamFailure(new ResourceAccessException("connection refused"));

		assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
		assertThat(result.getBody().getStatusCode()).isEqualTo("500");
		assertThat(result.getBody().getStatusDescription()).isEqualTo("Failed");
	}

	@Test
	void exceptionHandlerMapsServerErrorExceptionTo500() {
		ResponseEntity<Status> result = controller
				.handleDownstreamFailure(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

		assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
		assertThat(result.getBody().getStatusCode()).isEqualTo("500");
	}

}
