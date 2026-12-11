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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RowPredicateFlowTest {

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
	void listAppliesRowConditionsInSqlNotOnlyAfterLoad() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Row Harbor", "row.admin");
		MockHttpSession admin = login("/api/auth/login", "row_harbor", "row.admin", "harbor12345");
		String tableId = table(admin);

		String accessId = id(send(admin, "/api/tables/" + tableId + "/records", "{\"values\":{\"title\":\"Door\",\"category\":\"Access\"}}"));
		id(send(admin, "/api/tables/" + tableId + "/records", "{\"values\":{\"title\":\"Laptop\",\"category\":\"Hardware\"}}"));
		id(send(admin, "/api/tables/" + tableId + "/records", "{\"values\":{\"title\":\"Key\",\"category\":\"Access\"}}"));

		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"Row Employee","email":"employee@row.test","username":"row.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								"""))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/tables/" + tableId + "/access-rules")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"operation\":\"READ\",\"decision\":\"ALLOW\",\"subjectKind\":\"ROLE\",\"roleName\":\"EMPLOYEE\"}"))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/tables/" + tableId + "/access-rules")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"operation":"READ","decision":"ALLOW","subjectKind":"ROLE","roleName":"EMPLOYEE",
								 "conditions":[{"field":"category","operator":"is","value":"Access"}]}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.conditions[0].field").value("category"));

		MockHttpSession employee = login("/api/auth/login", "row_harbor", "row.employee", "person12345");
		String rows = load(employee, "/api/tables/" + tableId + "/records").getResponse().getContentAsString();
		List<String> ids = com.jayway.jsonpath.JsonPath.read(rows, "$[*].id");
		List<String> categories = com.jayway.jsonpath.JsonPath.read(rows, "$[*].values.category");
		assertEquals(2, ids.size());
		assertFalse(categories.contains("Hardware"));
		assertEquals(List.of("Access", "Access"), categories);
		assertTrue(ids.contains(accessId));
	}

	private String table(MockHttpSession admin) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "Row",
								  "label": "Row check",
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
