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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ListFilterFlowTest {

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
	void aSavedFilterBelongsToThePersonWhoSavedIt() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Filter Harbor", "filter.admin");
		create(operator, "Filter Other", "other.filter");
		MockHttpSession admin = login("/api/auth/login", "filter_harbor", "filter.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "filter_other", "other.filter", "harbor12345");
		String tableId = table(admin);
		String otherTable = table(other);

		mockMvc.perform(post("/api/tables/" + tableId + "/filters")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"\",\"conditions\":[{\"field\":\"category\",\"operator\":\"is\",\"value\":\"Access\"}]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Name is required"));
		mockMvc.perform(post("/api/tables/" + tableId + "/filters")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Access only\",\"conditions\":[]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Add a filter first"));
		MvcResult saved = mockMvc.perform(post("/api/tables/" + tableId + "/filters")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Access only\",\"conditions\":[{\"field\":\"category\",\"operator\":\"is\",\"value\":\"Access\"}]}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Access only"))
				.andExpect(jsonPath("$.conditions[0].value").value("Access"))
				.andReturn();
		String filterId = com.jayway.jsonpath.JsonPath.read(saved.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/tables/" + tableId + "/filters")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"access only\",\"conditions\":[{\"field\":\"category\",\"operator\":\"is\",\"value\":\"Access\"}]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("That filter name is already used"));

		mockMvc.perform(get("/api/tables/" + tableId + "/filters").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].conditions[0].operator").value("is"));

		mockMvc.perform(put("/api/tables/" + tableId + "/filters/" + filterId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Name is required"));
		mockMvc.perform(post("/api/tables/" + tableId + "/filters")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Hardware only\",\"conditions\":[{\"field\":\"category\",\"operator\":\"is\",\"value\":\"Hardware\"}]}"))
				.andExpect(status().isOk());
		mockMvc.perform(put("/api/tables/" + tableId + "/filters/" + filterId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"hardware only\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("That filter name is already used"));
		mockMvc.perform(put("/api/tables/" + tableId + "/filters/" + filterId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Access queue\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(filterId))
				.andExpect(jsonPath("$.name").value("Access queue"))
				.andExpect(jsonPath("$.conditions[0].value").value("Access"));
		mockMvc.perform(delete("/api/tables/" + tableId + "/filters/" + filterId).session(other))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/tables/" + tableId + "/filters/" + filterId).session(admin))
				.andExpect(status().isNoContent())
				.andExpect(content().string(""));
		mockMvc.perform(get("/api/tables/" + tableId + "/filters").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].name").value("Hardware only"));
		mockMvc.perform(delete("/api/tables/" + tableId + "/filters/" + filterId).session(admin))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Filter not found"));

		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"Filter Employee","email":"employee@filter.test","username":"filter.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								"""))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/tables/" + tableId + "/access-rules")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"operation\":\"READ\",\"decision\":\"ALLOW\",\"subjectKind\":\"ROLE\",\"roleName\":\"EMPLOYEE\"}"))
				.andExpect(status().isOk());
		MockHttpSession employee = login("/api/auth/login", "filter_harbor", "filter.employee", "person12345");
		mockMvc.perform(get("/api/tables/" + tableId + "/filters").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/tables/" + tableId + "/filters").session(other))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables/" + otherTable + "/filters").session(other))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	private String table(MockHttpSession admin) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "Files",
								  "label": "Filter check",
								  "groupName": "Keepers",
								  "fields": [
								    {"label": "Title", "type": "TEXT", "required": true},
								    {"label": "Category", "type": "CHOICE", "required": false, "choices": ["Hardware", "Access"]}
								  ]
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private void create(MockHttpSession operator, String name, String admin) throws Exception {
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
								  "products": ["HRSD"]
								}
								""".formatted(name, name, admin, name + " Admin")))
				.andExpect(status().isOk());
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
