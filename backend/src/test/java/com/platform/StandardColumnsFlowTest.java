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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class StandardColumnsFlowTest {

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
	void recordsExposeAuditPeopleAndSoftDeleteHidesFromLists() throws Exception {
		MockHttpSession admin = login("abc", "admin", "admin123");

		MvcResult table = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"applicationName":"Workspace","label":"Standard columns check","groupName":"Employees","fields":[{"label":"Title","type":"TEXT","required":true}]}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String tableId = com.jayway.jsonpath.JsonPath.read(table.getResponse().getContentAsString(), "$.id");

		MvcResult created = mockMvc.perform(post("/api/tables/" + tableId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"title\":\"Keep\"}}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.createdBy").isNotEmpty())
				.andExpect(jsonPath("$.updatedBy").isNotEmpty())
				.andExpect(jsonPath("$.updateCount").value(1))
				.andExpect(jsonPath("$.active").value(true))
				.andReturn();
		String createdBody = created.getResponse().getContentAsString();
		String recordId = com.jayway.jsonpath.JsonPath.read(createdBody, "$.id");
		String actorId = com.jayway.jsonpath.JsonPath.read(createdBody, "$.createdBy");
		assertFalse(actorId == null || actorId.isBlank());

		mockMvc.perform(put("/api/tables/" + tableId + "/records/" + recordId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"title\":\"Kept\"}}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.createdBy").value(actorId))
				.andExpect(jsonPath("$.updatedBy").value(actorId))
				.andExpect(jsonPath("$.updateCount").value(2))
				.andExpect(jsonPath("$.values.title").value("Kept"));

		mockMvc.perform(delete("/api/tables/" + tableId + "/records/" + recordId).session(admin))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/tables/" + tableId + "/records").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].id", not(hasItem(recordId))));

		mockMvc.perform(get("/api/tables/" + tableId + "/records/" + recordId).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false))
				.andExpect(jsonPath("$.createdBy").value(actorId))
				.andExpect(jsonPath("$.updatedBy").value(actorId))
				.andExpect(jsonPath("$.values.title").value("Kept"));

		mockMvc.perform(put("/api/tables/" + tableId + "/records/" + recordId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"title\":\"Again\"}}"))
				.andExpect(status().isNotFound());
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
