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

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HrLifecycleTest {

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
	void aProfileAndALifecycleEventOpenTheRightCases() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Profile Harbor",
								  "instanceName": "Profile Harbor",
								  "adminUsername": "profile.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Profile Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());

		MockHttpSession admin = login("/api/auth/login", "profile_harbor", "profile.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/HRSD/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(12));

		String tables = body(getJson(admin, "/api/tables"));
		String profileTable = tableId(tables, "Employee profile");
		String eventTable = tableId(tables, "Lifecycle event");
		String caseTable = tableId(tables, "HR case");
		String historyTable = tableId(tables, "Employment history");
		String managerId = person(admin, "Profile Manager", "manager@profile.test", "profile.manager", "EMPLOYEE");
		String employeeId = person(admin, "Profile Employee", "employee@profile.test", "profile.employee", "EMPLOYEE");
		person(admin, "Profile Other", "other@profile.test", "profile.other", "EMPLOYEE");
		person(admin, "Profile Agent", "agent@profile.test", "profile.agent", "HR_AGENT");

		MockHttpSession employee = login("/api/auth/login", "profile_harbor", "profile.employee", "person12345");
		MockHttpSession other = login("/api/auth/login", "profile_harbor", "profile.other", "person12345");
		MockHttpSession agent = login("/api/auth/login", "profile_harbor", "profile.agent", "person12345");

		mockMvc.perform(post("/api/tables/" + profileTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content(profileBody(employeeId, "Profile Employee", managerId)))
				.andExpect(status().isForbidden());

		MvcResult profile = mockMvc.perform(post("/api/tables/" + profileTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content(profileBody(employeeId, "Profile Employee", managerId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("EMP0001001"))
				.andExpect(jsonPath("$.values.department").value("Finance"))
				.andExpect(jsonPath("$.values.job").value("Analyst"))
				.andExpect(jsonPath("$.values.status").value("Active"))
				.andExpect(jsonPath("$.values.manager").value(managerId))
				.andReturn();
		String profileId = com.jayway.jsonpath.JsonPath.read(profile.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/tables/" + profileTable + "/records/" + profileId).session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.opened_for").value(employeeId));
		mockMvc.perform(get("/api/tables/" + profileTable + "/records/" + profileId).session(other))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/tables/" + profileTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content(profileBody(employeeId, "Profile Employee", managerId)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("This person already has a profile"));

		MvcResult hired = mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content(eventBody(employeeId, "Hire", "")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("LIFE0001001"))
				.andReturn();
		String hireId = com.jayway.jsonpath.JsonPath.read(hired.getResponse().getContentAsString(), "$.id");
		String cases = body(getJson(agent, "/api/tables/" + caseTable + "/records"));
		List<String> hireTasks = com.jayway.jsonpath.JsonPath.read(cases, "$[?(@.values.parent == '" + hireId + "')].values.short_description");
		assertEquals(new HashSet<>(List.of("Confirm the start date", "Set up payroll", "Prepare access", "Manager welcome")), new HashSet<>(hireTasks));
		List<String> openedFor = com.jayway.jsonpath.JsonPath.read(cases, "$[?(@.values.parent == '" + hireId + "')].values.opened_for");
		assertEquals(List.of(employeeId, employeeId, employeeId, employeeId), openedFor);
		List<String> centers = com.jayway.jsonpath.JsonPath.read(cases, "$[?(@.values.parent == '" + hireId + "')].values.center");
		assertEquals(List.of("General", "General", "General", "General"), centers);
		String jobs = body(getJson(agent, "/api/tables/" + historyTable + "/records"));
		String historyId = first(com.jayway.jsonpath.JsonPath.read(jobs, "$[?(@.values.job == 'Analyst')].id"));
		mockMvc.perform(get("/api/tables/" + historyTable + "/records/" + historyId).session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.department").value("Finance"))
				.andExpect(jsonPath("$.values.start_date").value("2026-01-15"))
				.andExpect(jsonPath("$.values.end_date").value(""))
				.andExpect(jsonPath("$.values.profile").value(profileId));
		mockMvc.perform(get("/api/tables/" + historyTable + "/records/" + historyId).session(other))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content(eventBody(employeeId, "Transfer", "Lead")))
				.andExpect(status().isOk());
		String afterTransfer = body(getJson(agent, "/api/tables/" + caseTable + "/records"));
		List<String> transferTasks = com.jayway.jsonpath.JsonPath.read(afterTransfer, "$[?(@.values.short_description == 'Confirm the new job')].id");
		assertEquals(1, transferTasks.size());
		mockMvc.perform(get("/api/tables/" + profileTable + "/records/" + profileId).session(agent))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.job").value("Lead"));
		String afterJobs = body(getJson(agent, "/api/tables/" + historyTable + "/records"));
		assertEquals("", first(com.jayway.jsonpath.JsonPath.read(afterJobs, "$[?(@.values.job == 'Lead')].values.end_date")));
		org.junit.jupiter.api.Assertions.assertFalse(first(com.jayway.jsonpath.JsonPath.read(afterJobs, "$[?(@.values.job == 'Analyst')].values.end_date")).isBlank());

		mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content(eventBody(employeeId, "Leave", "")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/tables/" + profileTable + "/records/" + profileId).session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.status").value("On leave"));
		mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content(eventBody(employeeId, "Offboarding", "")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/tables/" + profileTable + "/records/" + profileId).session(agent))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.status").value("Offboarded"));
		mockMvc.perform(get("/api/tables/" + caseTable + "/records/" + first(com.jayway.jsonpath.JsonPath.read(cases, "$[?(@.values.parent == '" + hireId + "')].id"))).session(employee))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/tables/" + eventTable + "/records/" + hireId).session(other))
				.andExpect(status().isNotFound());
	}

	private String profileBody(String openedFor, String name, String managerId) {
		return """
				{"values":{"opened_for":"%s","short_description":"%s","department":"Finance","job":"Analyst","location":"Pune","start_date":"2026-01-15","manager":"%s"}}
				""".formatted(openedFor, name, managerId);
	}

	private String eventBody(String openedFor, String event, String job) {
		String extra = job == null || job.isBlank() ? "" : ",\"job\":\"" + job + "\"";
		return """
				{"values":{"opened_for":"%s","event":"%s","short_description":"%s for the employee","description":"Lifecycle"%s}}
				""".formatted(openedFor, event, event, extra);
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
