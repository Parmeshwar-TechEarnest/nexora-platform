package com.platform;

import com.platform.config.EmbeddedDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OperatorMetricsFlowTest {

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) {
		EmbeddedDatabase.start();
		registry.add("spring.datasource.url", () -> System.getProperty("spring.datasource.url"));
		registry.add("spring.datasource.username", () -> "postgres");
		registry.add("spring.datasource.password", () -> "");
	}

	@Autowired
	private MockMvc mockMvc;

	@Test
	void operatorMetricsRequireASessionAndShowRequestCounts() throws Exception {
		mockMvc.perform(get("/api/operator/metrics"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/tables"))
				.andExpect(status().isUnauthorized());

		MockHttpSession operator = login("operator", "operator123");
		MvcResult result = mockMvc.perform(get("/api/operator/metrics").session(operator))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.requestCount").isNumber())
				.andExpect(jsonPath("$.failedRequests").isNumber())
				.andExpect(jsonPath("$.averageDurationMs").isNumber())
				.andExpect(jsonPath("$.maxDurationMs").isNumber())
				.andReturn();

		String body = result.getResponse().getContentAsString();
		assertTrue(body.contains("\"requestCount\""), body);
		long requestCount = readLong(body, "requestCount");
		long failedRequests = readLong(body, "failedRequests");
		assertTrue(requestCount >= 1, body);
		assertTrue(failedRequests >= 1, body);
	}

	private MockHttpSession login(String username, String password) throws Exception {
		return (MockHttpSession) mockMvc.perform(post("/api/operator/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"username":"%s","password":"%s"}
								""".formatted(username, password)))
				.andExpect(status().isOk())
				.andReturn()
				.getRequest()
				.getSession();
	}

	private static long readLong(String json, String field) {
		String marker = "\"" + field + "\":";
		int start = json.indexOf(marker);
		if (start < 0) {
			throw new IllegalArgumentException(field);
		}
		int valueStart = start + marker.length();
		int valueEnd = valueStart;
		while (valueEnd < json.length() && Character.isDigit(json.charAt(valueEnd))) {
			valueEnd++;
		}
		return Long.parseLong(json.substring(valueStart, valueEnd));
	}

}
