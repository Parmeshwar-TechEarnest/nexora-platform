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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FlowDesignerTest {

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
	void dryRunPreviewsStepsWithoutWritesAndRuntimeFailuresAreLogged() throws Exception {
		MockHttpSession admin = login("abc", "admin", "admin123");
		String taskId = id(mockMvc.perform(get("/api/tables").session(admin))
				.andExpect(status().isOk())
				.andReturn(), "$[?(@.label == 'Task')].id");
		MvcResult created = mockMvc.perform(post("/api/tables/" + taskId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"state":"Open","short_description":"Before dry run"}}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String recordId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

		String dryRunFlowName = "FLOW4 dry run " + UUID.randomUUID();
		MvcResult savedDryRun = mockMvc.perform(put("/api/flows")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "%s",
								  "table": "Task",
								  "when": "INBOUND_EMAIL",
								  "steps": [{
								    "action": "SET",
								    "taskTable": "Task",
								    "matchField": "Number",
								    "matchFrom": "Number",
								    "updateExisting": true,
								    "assignments": [{"field": "Short description", "value": "After dry run"}]
								  }]
								}
								""".formatted(dryRunFlowName)))
				.andExpect(status().isOk())
				.andReturn();
		String dryRunFlowId = com.jayway.jsonpath.JsonPath.read(savedDryRun.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(post("/api/flows/" + dryRunFlowId + "/test-run")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"recordId\":\"" + recordId + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PASSED"))
				.andExpect(jsonPath("$.steps[0].status").value("PASSED"))
				.andExpect(jsonPath("$.steps[0].detail").value(org.hamcrest.Matchers.containsString("Would update 1 matching Task record")))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("without changing records")));

		mockMvc.perform(get("/api/tables/" + taskId + "/records/" + recordId).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.short_description").value("Before dry run"));

		String missingNotice = "FLOW4 missing notification " + UUID.randomUUID();
		MvcResult savedFailingFlow = mockMvc.perform(put("/api/flows")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "FLOW4 failure %s",
								  "table": "Task",
								  "when": "AFTER_UPDATE",
								  "steps": [{
								    "action": "NOTIFY",
								    "notification": "%s",
								    "recipientField": "Opened for"
								  }]
								}
								""".formatted(UUID.randomUUID(), missingNotice)))
				.andExpect(status().isOk())
				.andReturn();
		String failingFlowId = com.jayway.jsonpath.JsonPath.read(savedFailingFlow.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(put("/api/tables/" + taskId + "/records/" + recordId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"state":"Open","short_description":"Trigger failure"}}
								"""))
				.andExpect(status().isBadRequest());

		mockMvc.perform(get("/api/flows/" + failingFlowId + "/errors").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].recordId").value(recordId))
				.andExpect(jsonPath("$[0].action").value("NOTIFY"))
				.andExpect(jsonPath("$[0].stepIndex").value(0))
				.andExpect(jsonPath("$[0].message").value("Unknown notification " + missingNotice));

		MvcResult unchanged = mockMvc.perform(get("/api/tables/" + taskId + "/records/" + recordId).session(admin))
				.andExpect(status().isOk())
				.andReturn();
		assertEquals("Before dry run", com.jayway.jsonpath.JsonPath.read(
				unchanged.getResponse().getContentAsString(),
				"$.values.short_description"
		));
	}

	private String id(MvcResult result, String path) throws Exception {
		List<String> ids = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), path);
		return ids.get(0);
	}

	private MockHttpSession login(String instance, String username, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"" + instance + "\",\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
