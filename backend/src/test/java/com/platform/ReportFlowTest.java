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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ReportFlowTest {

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
	void aSavedReportCountsOnlyReadableRowsForThatCompany() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Report Harbor", "report.admin", "[\"ITSM\"]");
		create(operator, "Report Other", "other.report", "[\"ITSM\"]");

		MockHttpSession admin = login("/api/auth/login", "report_harbor", "report.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "report_other", "other.report", "harbor12345");
		mockMvc.perform(post("/api/applications/ITSM/install").session(admin)).andExpect(status().isOk());
		mockMvc.perform(post("/api/applications/ITSM/install").session(other)).andExpect(status().isOk());
		String employeeId = person(admin, "Report Employee", "employee@report.test", "report.employee", "EMPLOYEE");
		MockHttpSession employee = login("/api/auth/login", "report_harbor", "report.employee", "person12345");

		String incidentTable = tableId(body(getJson(admin, "/api/tables")), "Incident");
		mockMvc.perform(post("/api/tables/" + incidentTable + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"Broken badge reader"}}
								""".formatted(employeeId)))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/tables/" + incidentTable + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"Printer jam"}}
								""".formatted(employeeId)))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/reports").session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Open incidents\",\"tableId\":\"%s\"}".formatted(incidentTable)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/reports").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"  \",\"tableId\":\"%s\"}".formatted(incidentTable)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Name is required"));

		MvcResult created = mockMvc.perform(post("/api/reports").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Open incidents\",\"tableId\":\"%s\"}".formatted(incidentTable)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Open incidents"))
				.andExpect(jsonPath("$.tableLabel").value("Incident"))
				.andExpect(jsonPath("$.conditions.length()").value(0))
				.andReturn();
		String reportId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/reports").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].name").value("Open incidents"));
		mockMvc.perform(get("/api/reports/" + reportId).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Open incidents"))
				.andExpect(jsonPath("$.count").value(2))
				.andExpect(jsonPath("$.tableLabel").value("Incident"));
		mockMvc.perform(get("/api/reports/" + reportId).session(employee))
				.andExpect(status().isForbidden());

		MvcResult filtered = mockMvc.perform(post("/api/reports").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name":"Badge incidents",
								  "tableId":"%s",
								  "conditions":[{"field":"short_description","operator":"contains","value":"badge"}]
								}
								""".formatted(incidentTable)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.conditions[0].field").value("short_description"))
				.andExpect(jsonPath("$.conditions[0].operator").value("contains"))
				.andExpect(jsonPath("$.conditions[0].value").value("badge"))
				.andReturn();
		String filteredId = com.jayway.jsonpath.JsonPath.read(filtered.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/reports/" + filteredId).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.count").value(1));
		MvcResult csv = mockMvc.perform(get("/api/reports/" + filteredId + "/export.csv").session(admin))
				.andExpect(status().isOk())
				.andReturn();
		String csvBody = csv.getResponse().getContentAsString();
		assertTrue(csvBody.contains("short_description"));
		assertTrue(csvBody.toLowerCase().contains("badge"));
		assertFalse(csvBody.toLowerCase().contains("printer jam"));
		mockMvc.perform(delete("/api/reports/" + filteredId).session(admin)).andExpect(status().isOk());

		String otherTable = tableId(body(getJson(other, "/api/tables")), "Incident");
		String otherEmployee = person(other, "Other Report Employee", "employee@other-report.test", "other.report.employee", "EMPLOYEE");
		mockMvc.perform(post("/api/tables/" + otherTable + "/records")
						.session(other)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"secretquill outage"}}
								""".formatted(otherEmployee)))
				.andExpect(status().isOk());
		MvcResult otherReport = mockMvc.perform(post("/api/reports").session(other)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Other incidents\",\"tableId\":\"%s\"}".formatted(otherTable)))
				.andExpect(status().isOk())
				.andReturn();
		String otherReportId = com.jayway.jsonpath.JsonPath.read(otherReport.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/reports/" + otherReportId).session(admin))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/reports/" + reportId).session(other))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/reports/" + otherReportId).session(other))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.count").value(1));

		assertTrue(body(getJson(admin, "/api/reports")).contains("Open incidents"));
		mockMvc.perform(delete("/api/reports/" + reportId).session(admin))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/reports/" + reportId).session(admin))
				.andExpect(status().isNotFound());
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
