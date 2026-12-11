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

import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RequestLimitFlowTest {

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
	void aCompanyCannotPassItsRequestLimit() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Rate Harbor", "rate.admin", "[\"HRSD\"]");
		create(operator, "Rate Other", "other.rate", "[\"HRSD\"]");
		String harborId = instanceId(body(getJson(operator, "/api/operator/instances")), "rate_harbor");

		mockMvc.perform(put("/api/operator/instances/" + harborId + "/request-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"requestsPerMinute\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Request limit must be at least 1"));
		mockMvc.perform(put("/api/operator/instances/" + harborId + "/request-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"requestsPerMinute\":2}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.requestsPerMinute").value(2));

		MockHttpSession admin = login("/api/auth/login", "rate_harbor", "rate.admin", "harbor12345");
		mockMvc.perform(get("/api/auth/me").session(admin)).andExpect(status().isOk());
		mockMvc.perform(get("/api/auth/me").session(admin)).andExpect(status().isOk());
		mockMvc.perform(get("/api/auth/me").session(admin))
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.message").value("This company can make 2 requests a minute"));
		mockMvc.perform(get("/api/operator/instances").session(operator)).andExpect(status().isOk());

		MockHttpSession other = login("/api/auth/login", "rate_other", "other.rate", "harbor12345");
		mockMvc.perform(get("/api/auth/me").session(other)).andExpect(status().isOk());
		mockMvc.perform(get("/api/auth/me").session(other)).andExpect(status().isOk());
		mockMvc.perform(get("/api/auth/me").session(other)).andExpect(status().isOk());

		mockMvc.perform(post("/api/operator/instances/" + harborId + "/uat")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"instanceName":"Rate Harbor UAT","adminUsername":"uat.rate","adminPassword":"harbor12345","adminDisplayName":"Rate Harbor UAT Admin"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.requestsPerMinute").value(2));

		mockMvc.perform(put("/api/operator/instances/" + harborId + "/request-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"requestsPerMinute\":null}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.requestsPerMinute").value(nullValue()));
		mockMvc.perform(get("/api/auth/me").session(admin)).andExpect(status().isOk());
	}

	private void create(MockHttpSession operator, String name, String admin, String products) throws Exception {
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "%s",
								  "instanceName": "%s",
								  "adminUsername": "%s",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "%s",
								  "products": %s
								}
								""".formatted(name, name, admin, name + " Admin", products)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.requestsPerMinute").value(nullValue()));
	}

	private String instanceId(String json, String slug) {
		Object value = com.jayway.jsonpath.JsonPath.read(json, "$[?(@.slug == '" + slug + "')].id");
		if (value instanceof List<?> list) {
			return String.valueOf(list.get(0));
		}
		return String.valueOf(value);
	}

	private String body(MvcResult result) throws Exception {
		return result.getResponse().getContentAsString();
	}

	private MvcResult getJson(MockHttpSession session, String path) throws Exception {
		return mockMvc.perform(get(path).session(session)).andExpect(status().isOk()).andReturn();
	}

	private MockHttpSession login(String path, String instance, String username, String password) throws Exception {
		String body = instance == null
				? "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"
				: "{\"instanceSlug\":\"" + instance + "\",\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
		MvcResult result = mockMvc.perform(post(path)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
