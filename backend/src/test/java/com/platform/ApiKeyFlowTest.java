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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ApiKeyFlowTest {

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
	void adminCreatesApiKeyThatAuthenticatesThenRevokeBlocksIt() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Key Harbor",
								  "instanceName": "Key Harbor",
								  "adminUsername": "key.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Key Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());

		MockHttpSession admin = login("/api/auth/login", "key_harbor", "key.admin", "harbor12345");
		MvcResult people = mockMvc.perform(get("/api/directory/people").session(admin))
				.andExpect(status().isOk())
				.andReturn();
		String userId = com.jayway.jsonpath.JsonPath.read(
				people.getResponse().getContentAsString(),
				"$[?(@.username == 'key.admin')].id"
		).toString().replaceAll("[\\[\\]\"]", "");

		MvcResult created = mockMvc.perform(post("/api/api-keys")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Inbound sync",
								  "userId": "%s"
								}
								""".formatted(userId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Inbound sync"))
				.andExpect(jsonPath("$.token").isNotEmpty())
				.andExpect(jsonPath("$.tokenPrefix").isNotEmpty())
				.andReturn();
		String token = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.token");
		String keyId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/auth/me").header("X-Platform-Api-Key", token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("key.admin"));

		mockMvc.perform(get("/api/api-keys").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].token").doesNotExist())
				.andExpect(jsonPath("$[0].name").value("Inbound sync"));

		mockMvc.perform(delete("/api/api-keys/" + keyId).session(admin))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/auth/me").header("X-Platform-Api-Key", token))
				.andExpect(status().isUnauthorized());
	}

	private MockHttpSession login(String path, String instanceSlug, String username, String password) throws Exception {
		String body = instanceSlug == null
				? "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)
				: "{\"instanceSlug\":\"%s\",\"username\":\"%s\",\"password\":\"%s\"}".formatted(instanceSlug, username, password);
		MvcResult result = mockMvc.perform(post(path)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
