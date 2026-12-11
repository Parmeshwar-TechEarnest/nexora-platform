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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SearchFlowTest {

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
	void searchFindsAnIncidentOnlyInsideThatCompany() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Search Harbor", "search.admin", "[\"ITSM\"]");
		create(operator, "Search Other", "other.admin", "[\"ITSM\"]");

		MockHttpSession admin = login("/api/auth/login", "search_harbor", "search.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "search_other", "other.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/ITSM/install").session(admin)).andExpect(status().isOk());
		mockMvc.perform(post("/api/applications/ITSM/install").session(other)).andExpect(status().isOk());

		String callerId = person(admin, "Search Caller", "caller@search.test", "search.caller", "EMPLOYEE");
		String employeeId = person(admin, "Search Employee", "employee@search.test", "search.employee", "EMPLOYEE");
		MockHttpSession employee = login("/api/auth/login", "search_harbor", "search.employee", "person12345");

		String incidentTable = tableId(body(getJson(admin, "/api/tables")), "Incident");
		MvcResult opened = mockMvc.perform(post("/api/tables/" + incidentTable + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"Printer jam in the annex","description":"The velvetcord ribbon slipped"}}
								""".formatted(callerId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("INC0001001"))
				.andReturn();
		String incidentId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/search").session(admin).param("q", ""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/search").session(admin).param("q", "a"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/search").session(admin).param("q", "velvetcord"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].tableId").value(incidentTable))
				.andExpect(jsonPath("$[0].tableLabel").value("Incident"))
				.andExpect(jsonPath("$[0].recordId").value(incidentId))
				.andExpect(jsonPath("$[0].number").value("INC0001001"))
				.andExpect(jsonPath("$[0].shortDescription").value("Printer jam in the annex"));
		mockMvc.perform(get("/api/search").session(admin).param("q", "ANNEX"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].number").value("INC0001001"));
		mockMvc.perform(get("/api/search").session(other).param("q", "velvetcord"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/search").session(employee).param("q", "velvetcord"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		String employeeTable = tableId(body(getJson(employee, "/api/tables")), "Incident");
		mockMvc.perform(post("/api/tables/" + employeeTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"My own stapler"}}
								""".formatted(employeeId)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/search").session(employee).param("q", "stapler"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].shortDescription").value("My own stapler"));
		mockMvc.perform(get("/api/search").session(employee).param("q", "velvetcord"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(post("/api/tables/" + incidentTable + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"Network velvetcord spare","description":"Spare kit"}}
								""".formatted(callerId)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/search").session(admin).param("q", "velvetcord"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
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
