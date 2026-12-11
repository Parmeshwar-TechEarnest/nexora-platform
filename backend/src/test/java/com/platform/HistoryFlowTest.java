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

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HistoryFlowTest {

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
	void historyNamesThePersonWhoSavedTheIncident() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Audit Harbor", "audit.admin", "[\"ITSM\"]");

		MockHttpSession admin = login("/api/auth/login", "audit_harbor", "audit.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/ITSM/install").session(admin)).andExpect(status().isOk());

		String employeeId = person(admin, "Audit Employee", "employee@audit.test", "audit.employee", "EMPLOYEE");
		person(admin, "Audit Outsider", "outsider@audit.test", "audit.outsider", "EMPLOYEE");
		MockHttpSession employee = login("/api/auth/login", "audit_harbor", "audit.employee", "person12345");
		MockHttpSession outsider = login("/api/auth/login", "audit_harbor", "audit.outsider", "person12345");

		String incidentTable = tableId(body(getJson(admin, "/api/tables")), "Incident");
		MvcResult opened = mockMvc.perform(post("/api/tables/" + incidentTable + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"Printer jam in the annex","description":"The ribbon slipped"}}
								""".formatted(employeeId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("INC0001001"))
				.andReturn();
		String incidentId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId + "/history").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.fieldName == '__created__')].author", hasItem("Audit Harbor Admin")));

		mockMvc.perform(put("/api/tables/" + incidentTable + "/records/" + incidentId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","state":"Open","short_description":"Printer jam cleared","description":"The ribbon slipped","work_notes":"Replaced the ribbon"}}
								""".formatted(employeeId)))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId + "/history").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.fieldName == '__created__')].entryKind", hasItem("CREATED")))
				.andExpect(jsonPath("$[?(@.fieldName == '__created__')].author", hasItem("Audit Harbor Admin")))
				.andExpect(jsonPath("$[?(@.fieldName == 'short_description' && @.newValue == 'Printer jam cleared')].author", hasItem("Audit Harbor Admin")))
				.andExpect(jsonPath("$[?(@.fieldName == 'short_description' && @.newValue == 'Printer jam cleared')].oldValue", hasItem("Printer jam in the annex")))
				.andExpect(jsonPath("$[?(@.fieldName == 'short_description' && @.newValue == 'Printer jam cleared')].entryKind", hasItem("CHANGE")))
				.andExpect(jsonPath("$[?(@.fieldName == 'work_notes' && @.entryKind == 'WORK_NOTE')].author", hasItem("Audit Harbor Admin")))
				.andExpect(jsonPath("$[?(@.fieldName == 'work_notes' && @.entryKind == 'WORK_NOTE')].newValue", hasItem("Replaced the ribbon")));

		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId + "/history").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.fieldName == 'short_description' && @.newValue == 'Printer jam cleared')].author", hasItem("Audit Harbor Admin")))
				.andExpect(jsonPath("$[?(@.fieldName == 'work_notes')]").isEmpty());

		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId + "/history").session(outsider))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/tables/" + incidentTable + "/records/" + incidentId).session(admin))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId + "/history").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.fieldName == '__deleted__')].entryKind", hasItem("DELETED")))
				.andExpect(jsonPath("$[?(@.fieldName == '__deleted__')].author", hasItem("Audit Harbor Admin")));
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
				.andExpect(status().isOk());
	}

	private String person(MockHttpSession admin, String name, String email, String username, String role) throws Exception {
		return com.jayway.jsonpath.JsonPath.read(mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"%s","email":"%s","username":"%s","password":"person12345","active":true,"roles":["%s"]}
								""".formatted(name, email, username, role)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private String tableId(String json, String label) {
		return first(com.jayway.jsonpath.JsonPath.read(json, "$[?(@.label == '" + label + "')].id"));
	}

	private String first(Object value) {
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
