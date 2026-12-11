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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccessOrderFlowTest {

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
	void denyWinsAtTableFieldAndRowInOrder() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Order Harbor", "order.admin");
		MockHttpSession admin = login("/api/auth/login", "order_harbor", "order.admin", "harbor12345");
		String tableId = table(admin);

		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"Order Employee","email":"employee@order.test","username":"order.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								"""))
				.andExpect(status().isOk());
		MockHttpSession employee = login("/api/auth/login", "order_harbor", "order.employee", "person12345");

		rule(admin, tableId, "{\"operation\":\"READ\",\"decision\":\"ALLOW\",\"subjectKind\":\"ROLE\",\"roleName\":\"EMPLOYEE\"}");
		rule(admin, tableId, "{\"operation\":\"READ\",\"decision\":\"DENY\",\"subjectKind\":\"ROLE\",\"roleName\":\"EMPLOYEE\"}");
		mockMvc.perform(get("/api/tables/" + tableId).session(employee)).andExpect(status().isForbidden());

		String openId = table(admin, "Order open");
		rule(admin, openId, "{\"operation\":\"READ\",\"decision\":\"ALLOW\",\"subjectKind\":\"ROLE\",\"roleName\":\"EMPLOYEE\"}");
		rule(admin, openId, "{\"operation\":\"READ\",\"decision\":\"DENY\",\"subjectKind\":\"ROLE\",\"roleName\":\"EMPLOYEE\",\"fieldName\":\"secret\"}");
		String form = load(employee, "/api/tables/" + openId + "/form").getResponse().getContentAsString();
		List<String> fields = com.jayway.jsonpath.JsonPath.read(form, "$.sections[*].fields[*]");
		assertFalse(fields.contains("secret"));
		assertTrue(fields.contains("title"));

		String rowId = table(admin, "Order rows");
		String accessId = id(send(admin, "/api/tables/" + rowId + "/records", "{\"values\":{\"title\":\"Door\",\"category\":\"Access\",\"secret\":\"x\"}}"));
		String hardwareId = id(send(admin, "/api/tables/" + rowId + "/records", "{\"values\":{\"title\":\"Laptop\",\"category\":\"Hardware\",\"secret\":\"y\"}}"));
		rule(admin, rowId, "{\"operation\":\"READ\",\"decision\":\"ALLOW\",\"subjectKind\":\"ROLE\",\"roleName\":\"EMPLOYEE\"}");
		rule(admin, rowId, """
				{"operation":"READ","decision":"ALLOW","subjectKind":"ROLE","roleName":"EMPLOYEE",
				 "conditions":[{"field":"category","operator":"is","value":"Access"}]}
				""");
		rule(admin, rowId, """
				{"operation":"READ","decision":"DENY","subjectKind":"ROLE","roleName":"EMPLOYEE",
				 "conditions":[{"field":"title","operator":"is","value":"Door"}]}
				""");
		String rows = load(employee, "/api/tables/" + rowId + "/records").getResponse().getContentAsString();
		List<String> ids = com.jayway.jsonpath.JsonPath.read(rows, "$[*].id");
		assertEquals(List.of(), ids);
		mockMvc.perform(get("/api/tables/" + rowId + "/records/" + accessId).session(employee)).andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables/" + rowId + "/records/" + hardwareId).session(employee)).andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables/" + rowId + "/records/" + accessId).session(admin)).andExpect(status().isOk());
	}

	private String table(MockHttpSession admin) throws Exception {
		return table(admin, "Order check");
	}

	private String table(MockHttpSession admin, String label) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "Order",
								  "label": "%s",
								  "groupName": "Keepers",
								  "fields": [
								    {"label": "Title", "type": "TEXT", "required": true},
								    {"label": "Category", "type": "CHOICE", "required": false, "choices": ["Hardware", "Access"]},
								    {"label": "Secret", "type": "TEXT", "required": false}
								  ]
								}
								""".formatted(label)))
				.andExpect(status().isOk())
				.andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private void rule(MockHttpSession admin, String tableId, String body) throws Exception {
		mockMvc.perform(post("/api/tables/" + tableId + "/access-rules")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk());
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

	private String id(MvcResult result) throws Exception {
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private MvcResult load(MockHttpSession session, String path) throws Exception {
		return mockMvc.perform(get(path).session(session)).andExpect(status().isOk()).andReturn();
	}

	private MvcResult send(MockHttpSession session, String path, String body) throws Exception {
		return mockMvc.perform(post(path).session(session).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isOk())
				.andReturn();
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
