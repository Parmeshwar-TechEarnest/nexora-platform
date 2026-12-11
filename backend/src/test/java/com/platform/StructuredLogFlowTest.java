package com.platform;

import com.platform.config.EmbeddedDatabase;
import com.platform.observability.RequestMetrics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class StructuredLogFlowTest {

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) {
		EmbeddedDatabase.start();
		registry.add("spring.datasource.url", () -> System.getProperty("spring.datasource.url"));
		registry.add("spring.datasource.username", () -> "postgres");
		registry.add("spring.datasource.password", () -> "");
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RequestMetrics metrics;

	@Test
	void aFailedApiCallIncreasesTheHealthFailureCount() throws Exception {
		long before = metrics.failedRequests();
		long requestsBefore = metrics.snapshot().requestCount();
		mockMvc.perform(get("/api/tables"))
				.andExpect(status().isUnauthorized());
		assertTrue(metrics.failedRequests() >= before + 1);
		assertTrue(metrics.snapshot().requestCount() >= requestsBefore + 1);

		mockMvc.perform(get("/api/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("up"))
				.andExpect(jsonPath("$.failedRequests").isNumber());
		assertTrue(metrics.failedRequests() >= before + 1);
	}

}
