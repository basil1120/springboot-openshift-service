package com.sprintel.main.controllers;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import com.sprintel.main.controllers.CommonController.MicroserviceProperties;
import com.sprintel.main.entities.Status;

@WebMvcTest(controllers = CommonController.class, properties = {
		"microservices.department.url=http://department-test:8080",
		"app.version=1.0.0-test",
		"app.cors.allowed-origins=http://localhost:3000" })
// @WebMvcTest does not pick up @ConfigurationPropertiesScan from HandlerApplication, so the
// properties bean CommonController depends on must be enabled explicitly in the slice.
@EnableConfigurationProperties(MicroserviceProperties.class)
@ActiveProfiles("test")
class CommonControllerWebTest {

	@Autowired
	private MockMvc mockMvc;

	// Boot 3.4: @MockBean is deprecated, use @MockitoBean
	// (org.springframework.test.context.bean.override.mockito.MockitoBean)
	@MockitoBean
	private RestTemplate restTemplate;

	@Test
	void getStatusEndpointReturnsJson() throws Exception {
		mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/status"))
				.andExpect(MockMvcResultMatchers.status().isOk())
				.andExpect(MockMvcResultMatchers.jsonPath("$.statusCode").value("000"))
				.andExpect(MockMvcResultMatchers.jsonPath("$.statusDescription").value("Success"));
	}

	@Test
	void postStatusEndpointReturnsJson() throws Exception {
		when(restTemplate.getForEntity(anyString(), eq(Status.class)))
				.thenReturn(ResponseEntity.ok(new Status()));

		mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/status"))
				.andExpect(MockMvcResultMatchers.status().isOk())
				.andExpect(MockMvcResultMatchers.jsonPath("$.statusCode").value("200"));
	}

	@Test
	void postStatusMapsNon2xxDownstreamTo5xx() throws Exception {
		when(restTemplate.getForEntity(anyString(), eq(Status.class)))
				.thenReturn(ResponseEntity.status(HttpStatus.NO_CONTENT).build());

		mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/status"))
				.andExpect(MockMvcResultMatchers.status().isBadGateway())
				.andExpect(MockMvcResultMatchers.jsonPath("$.statusDescription").value("Failed"));
	}

	@Test
	void postStatusMapsDownstreamFailureTo5xx() throws Exception {
		when(restTemplate.getForEntity(anyString(), eq(Status.class)))
				.thenThrow(new ResourceAccessException("connection refused"));

		// no more 200-with-empty-body: downstream failures surface as 5xx
		mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/status"))
				.andExpect(MockMvcResultMatchers.status().isInternalServerError())
				.andExpect(MockMvcResultMatchers.jsonPath("$.statusCode").value("500"));
	}

}
