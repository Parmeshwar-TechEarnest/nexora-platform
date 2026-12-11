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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccessRuleTest {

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
	void rulesAllowOrDenyARoleDownToAFieldOrARow() throws Exception {
		MockHttpSession admin = login("abc", "admin", "admin123");
		MockHttpSession employee = login("abc", "employee", "employee123");
		MockHttpSession outsider = login("abc", "outsider", "outsider123");
		String taskId = id(load(admin, "/api/tables"), "$[?(@.label == 'Task')].id");
		String employeeId = id(load(admin, "/api/directory/assignees"), "$[?(@.username == 'employee')].id");
		String adminId = id(load(admin, "/api/directory/assignees"), "$[?(@.username == 'admin')].id");
		String employeesId = id(load(admin, "/api/groups"), "$[?(@.name == 'Employees')].id");
		String quietId = com.jayway.jsonpath.JsonPath.read(send(admin, "/api/directory/groups", "{\"name\":\"Quiet desk\"}").getResponse().getContentAsString(), "$.id");

		String passId = createTaskTable(admin, taskId, "Pass desk", "PSD", "Wage");
		String bookId = createPlainTable(admin, "Wage book");

		mockMvc.perform(get("/api/tables/" + passId).session(outsider)).andExpect(status().isForbidden());
		mockMvc.perform(post("/api/tables/" + passId + "/access-rules").session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content(rule("READ", "DENY", "EMPLOYEE", null, null)))
				.andExpect(status().isForbidden());

		String createDeny = ruleId(admin, passId, rule("CREATE", "DENY", "EMPLOYEE", null, null));
		mockMvc.perform(post("/api/tables/" + passId + "/records").session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content(record(employeeId, "Blocked", null, null)))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/tables/" + passId + "/access-rules/" + createDeny).session(admin)).andExpect(status().isNoContent());

		String mineId = com.jayway.jsonpath.JsonPath.read(
				send(employee, "/api/tables/" + passId + "/records", record(employeeId, "Mine", null, null)).getResponse().getContentAsString(),
				"$.id");
		change(admin, "/api/tables/" + passId + "/records/" + mineId, record(employeeId, "Mine", null, "10"));
		String theirsId = com.jayway.jsonpath.JsonPath.read(
				send(admin, "/api/tables/" + passId + "/records", record(adminId, "Theirs", employeesId, "99")).getResponse().getContentAsString(),
				"$.id");
		String hiddenId = com.jayway.jsonpath.JsonPath.read(
				send(admin, "/api/tables/" + passId + "/records", record(adminId, "Hidden", quietId, "7")).getResponse().getContentAsString(),
				"$.id");

		ruleId(admin, passId, rule("READ", "DENY", "EMPLOYEE", "wage", null));
		String employeeForm = load(employee, "/api/tables/" + passId + "/form").getResponse().getContentAsString();
		List<String> formFields = com.jayway.jsonpath.JsonPath.read(employeeForm, "$.sections[*].fields[*]");
		assertFalse(formFields.contains("wage"));
		String employeeTable = load(employee, "/api/tables/" + passId).getResponse().getContentAsString();
		assertEquals(List.of(), com.jayway.jsonpath.JsonPath.read(employeeTable, "$.fields[?(@.name == 'wage')].name"));
		String employeeRows = load(employee, "/api/tables/" + passId + "/records").getResponse().getContentAsString();
		assertEquals(List.of(), com.jayway.jsonpath.JsonPath.read(employeeRows, "$[?(@.id == '" + mineId + "')].values.wage"));
		String adminRows = load(admin, "/api/tables/" + passId + "/records").getResponse().getContentAsString();
		assertEquals(List.of("10"), com.jayway.jsonpath.JsonPath.read(adminRows, "$[?(@.id == '" + mineId + "')].values.wage"));

		change(employee, "/api/tables/" + passId + "/records/" + mineId, record(employeeId, "Mine updated", null, null));
		adminRows = load(admin, "/api/tables/" + passId + "/records").getResponse().getContentAsString();
		assertEquals(List.of("Mine updated"), com.jayway.jsonpath.JsonPath.read(adminRows, "$[?(@.id == '" + mineId + "')].values.short_description"));
		assertEquals(List.of("10"), com.jayway.jsonpath.JsonPath.read(adminRows, "$[?(@.id == '" + mineId + "')].values.wage"));

		ruleId(admin, passId, rule("READ", "ALLOW", "EMPLOYEE", null, "OPENED_FOR_ME"));
		employeeRows = load(employee, "/api/tables/" + passId + "/records").getResponse().getContentAsString();
		assertEquals(List.of(mineId), com.jayway.jsonpath.JsonPath.read(employeeRows, "$[*].id"));
		mockMvc.perform(get("/api/tables/" + passId + "/records/" + theirsId + "/history").session(employee)).andExpect(status().isNotFound());
		mockMvc.perform(put("/api/tables/" + passId + "/records/" + hiddenId).session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content(record(employeeId, "Taken", null, null)))
				.andExpect(status().isNotFound());

		ruleId(admin, passId, rule("READ", "ALLOW", "EMPLOYEE", null, "ASSIGNMENT_GROUP"));
		employeeRows = load(employee, "/api/tables/" + passId + "/records").getResponse().getContentAsString();
		List<String> visible = com.jayway.jsonpath.JsonPath.read(employeeRows, "$[*].id");
		assertTrue(visible.contains(mineId));
		assertTrue(visible.contains(theirsId));
		assertFalse(visible.contains(hiddenId));

		String spareId = com.jayway.jsonpath.JsonPath.read(
				send(employee, "/api/tables/" + passId + "/records", record(employeeId, "Spare", null, null)).getResponse().getContentAsString(),
				"$.id");
		mockMvc.perform(delete("/api/tables/" + passId + "/records/" + spareId).session(employee)).andExpect(status().isForbidden());
		ruleId(admin, passId, rule("DELETE", "ALLOW", "EMPLOYEE", null, null));
		mockMvc.perform(delete("/api/tables/" + passId + "/records/" + spareId).session(employee)).andExpect(status().isNoContent());
		String spareTwo = com.jayway.jsonpath.JsonPath.read(
				send(employee, "/api/tables/" + passId + "/records", record(employeeId, "Spare two", null, null)).getResponse().getContentAsString(),
				"$.id");
		ruleId(admin, passId, rule("DELETE", "DENY", "EMPLOYEE", null, null));
		mockMvc.perform(delete("/api/tables/" + passId + "/records/" + spareTwo).session(employee)).andExpect(status().isForbidden());

		mockMvc.perform(post("/api/tables/" + passId + "/execute").session(employee)).andExpect(status().isForbidden());
		ruleId(admin, passId, rule("EXECUTE", "ALLOW", "EMPLOYEE", null, null));
		mockMvc.perform(post("/api/tables/" + passId + "/execute").session(employee)).andExpect(status().isNoContent());
		ruleId(admin, passId, rule("EXECUTE", "DENY", "EMPLOYEE", null, null));
		mockMvc.perform(post("/api/tables/" + passId + "/execute").session(employee)).andExpect(status().isForbidden());

		mockMvc.perform(get("/api/tables/" + bookId).session(employee)).andExpect(status().isOk());
		ruleId(admin, bookId, rule("READ", "DENY", "EMPLOYEE", null, null));
		mockMvc.perform(get("/api/tables/" + bookId).session(employee)).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/tables/" + bookId).session(admin)).andExpect(status().isOk());
		mockMvc.perform(post("/api/tables/" + passId + "/access-rules").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(rule("READ", "DENY", "EMPLOYEE", "wage", "OPENED_FOR_ME")))
				.andExpect(status().isBadRequest());
	}

	private String rule(String operation, String decision, String role, String field, String row) {
		String fieldJson = field == null ? "" : ",\"fieldName\":\"" + field + "\"";
		String rowJson = row == null ? "" : ",\"rowCondition\":\"" + row + "\"";
		return """
				{"operation":"%s","decision":"%s","subjectKind":"ROLE","roleName":"%s"%s%s}
				""".formatted(operation, decision, role, fieldJson, rowJson);
	}

	private String record(String openedFor, String summary, String group, String wage) {
		String groupJson = group == null ? "" : ",\"assignment_group\":\"" + group + "\"";
		String wageJson = wage == null ? "" : ",\"wage\":\"" + wage + "\"";
		return """
				{"values":{"short_description":"%s","state":"Open","opened_for":"%s"%s%s}}
				""".formatted(summary, openedFor, groupJson, wageJson);
	}

	private String ruleId(MockHttpSession session, String tableId, String body) throws Exception {
		return com.jayway.jsonpath.JsonPath.read(send(session, "/api/tables/" + tableId + "/access-rules", body).getResponse().getContentAsString(), "$.id");
	}

	private String createTaskTable(MockHttpSession session, String taskId, String label, String prefix, String extra) throws Exception {
		String body = """
				{"applicationName":"Gate","label":"%s","groupName":"Employees","extendsTableId":"%s","numberPrefix":"%s","fields":[{"label":"%s","type":"TEXT","required":false}]}
				""".formatted(label, taskId, prefix, extra);
		return com.jayway.jsonpath.JsonPath.read(send(session, "/api/tables", body).getResponse().getContentAsString(), "$.id");
	}

	private String createPlainTable(MockHttpSession session, String label) throws Exception {
		String body = """
				{"applicationName":"Gate","label":"%s","groupName":"Employees","fields":[{"label":"Note","type":"TEXT","required":true}]}
				""".formatted(label);
		return com.jayway.jsonpath.JsonPath.read(send(session, "/api/tables", body).getResponse().getContentAsString(), "$.id");
	}

	private MvcResult load(MockHttpSession session, String path) throws Exception {
		return mockMvc.perform(get(path).session(session)).andExpect(status().isOk()).andReturn();
	}

	private MvcResult send(MockHttpSession session, String path, String body) throws Exception {
		return mockMvc.perform(post(path).session(session).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isOk())
				.andReturn();
	}

	private MvcResult change(MockHttpSession session, String path, String body) throws Exception {
		return mockMvc.perform(put(path).session(session).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isOk())
				.andReturn();
	}

	private String id(MvcResult result, String path) throws Exception {
		List<String> ids = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), path);
		assertFalse(ids.isEmpty());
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
