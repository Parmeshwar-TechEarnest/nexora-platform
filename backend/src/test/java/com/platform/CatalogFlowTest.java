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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CatalogFlowTest {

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
	void aPackageCatalogCreatesARequestAndFulfillmentTasks() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		publish(operator, "DESK", "Desk", "Desk log", "DSK", "Front desk", "Front desk catalog", "Expect a visitor", "Visitor name",
				"[{\"shortDescription\":\"Prepare a badge\",\"assignmentGroup\":\"Front desk\"},{\"shortDescription\":\"Walk the visitor\",\"assignmentGroup\":\"Front desk\"}]");
		publish(operator, "DOOR", "Door", "Door log", "DOR", "Gate desk", "Gate catalog", "Open the gate", "Driver",
				"[{\"shortDescription\":\"Check the gate\",\"assignmentGroup\":\"Gate desk\"}]");

		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Catalog Harbor",
								  "instanceName": "Catalog Harbor Production",
								  "adminUsername": "catalog.admin",
								  "adminPassword": "catalog12345",
								  "adminDisplayName": "Catalog Admin",
								  "products": ["DESK", "DOOR"]
								}
								"""))
				.andExpect(status().isOk());

		MockHttpSession admin = login("/api/auth/login", "catalog_harbor_production", "catalog.admin", "catalog12345");
		mockMvc.perform(post("/api/applications/DESK/install").session(admin)).andExpect(status().isOk());
		mockMvc.perform(post("/api/applications/DOOR/install").session(admin)).andExpect(status().isOk());

		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(person("Catalog Employee", "employee@catalog.test", "catalog.employee")))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(person("Front Agent", "front@catalog.test", "catalog.front")))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(person("Gate Agent", "gate@catalog.test", "catalog.gate")))
				.andExpect(status().isOk());
		assign(admin, "Front desk", "catalog.front");
		assign(admin, "Gate desk", "catalog.gate");

		String catalogs = getJson(admin, "/api/catalogs");
		String visitor = first(com.jayway.jsonpath.JsonPath.read(catalogs, "$[?(@.name == 'Front desk catalog')].items[?(@.name == 'Expect a visitor')].id"));
		String gate = first(com.jayway.jsonpath.JsonPath.read(catalogs, "$[?(@.name == 'Gate catalog')].items[?(@.name == 'Open the gate')].id"));

		MockHttpSession employee = login("/api/auth/login", "catalog_harbor_production", "catalog.employee", "person12345");
		mockMvc.perform(post("/api/catalogs/items/" + visitor + "/submit")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"answers":{},"comment":"Please expect Ada"}
								"""))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/api/catalogs/items/" + visitor + "/submit")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"answers":{"Visitor name":"Ada"},"comment":"Please expect Ada"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.requestNumber").value("REQ0001001"))
				.andExpect(jsonPath("$.fulfillment.length()").value(2))
				.andExpect(jsonPath("$.fulfillment[0].number").value("FFL0001001"))
				.andExpect(jsonPath("$.fulfillment[1].number").value("FFL0001002"));
		mockMvc.perform(post("/api/catalogs/items/" + gate + "/submit")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"answers":{"Driver":"Sam"},"comment":"Sam is driving"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.requestNumber").value("REQ0001002"))
				.andExpect(jsonPath("$.fulfillment[0].number").value("FFL0001003"));

		String requestTable = tableId(getJson(employee, "/api/tables"), "Request");
		String requests = getJson(employee, "/api/tables/" + requestTable + "/records");
		assertEquals(List.of("Please expect Ada"), com.jayway.jsonpath.JsonPath.read(requests, "$[?(@.values.number == 'REQ0001001')].values.comments"));
		assertEquals(List.of("Visitor name: Ada"), com.jayway.jsonpath.JsonPath.read(requests, "$[?(@.values.number == 'REQ0001001')].values.description"));
		assertEquals(List.of(false), com.jayway.jsonpath.JsonPath.read(requests, "$[?(@.values.number == 'REQ0001001')].workNotesVisible"));
		List<Object> rows = com.jayway.jsonpath.JsonPath.read(requests, "$");
		assertEquals(2, rows.size());

		String fulfillmentTable = tableId(getJson(admin, "/api/tables"), "Fulfillment");
		mockMvc.perform(get("/api/tables/" + fulfillmentTable).session(employee))
				.andExpect(status().isForbidden());

		MockHttpSession front = login("/api/auth/login", "catalog_harbor_production", "catalog.front", "person12345");
		String frontRows = getJson(front, "/api/tables/" + fulfillmentTable + "/records");
		List<String> frontDescriptions = com.jayway.jsonpath.JsonPath.read(frontRows, "$[*].values.short_description");
		assertEquals(List.of("Prepare a badge", "Walk the visitor"), frontDescriptions.stream().sorted().toList());
		assertFalse(frontDescriptions.contains("Check the gate"));
		String badgeId = first(com.jayway.jsonpath.JsonPath.read(frontRows, "$[?(@.values.short_description == 'Prepare a badge')].id"));
		String assignmentGroup = first(com.jayway.jsonpath.JsonPath.read(frontRows, "$[?(@.values.short_description == 'Prepare a badge')].values.assignment_group"));
		String parent = first(com.jayway.jsonpath.JsonPath.read(frontRows, "$[?(@.values.short_description == 'Prepare a badge')].values.parent"));
		mockMvc.perform(put("/api/tables/" + fulfillmentTable + "/records/" + badgeId)
						.session(front)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Prepare a badge","state":"Open","assignment_group":"%s","parent":"%s","work_notes":"Badge printed"}}
								""".formatted(assignmentGroup, parent)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workNotesVisible").value(true))
				.andExpect(jsonPath("$.values.work_notes").value("Badge printed"));

		MockHttpSession gateAgent = login("/api/auth/login", "catalog_harbor_production", "catalog.gate", "person12345");
		mockMvc.perform(get("/api/tables/" + fulfillmentTable + "/records").session(gateAgent))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].values.short_description").value("Check the gate"))
				.andExpect(jsonPath("$[0].values.number").value("FFL0001003"));
	}

	private void publish(
			MockHttpSession operator,
			String code,
			String name,
			String table,
			String prefix,
			String group,
			String catalog,
			String item,
			String question,
			String fulfillment
	) throws Exception {
		mockMvc.perform(post("/api/operator/packages")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "code": "%s",
								  "name": "%s",
								  "description": "Catalog for %s",
								  "tables": [{
								    "label": "%s",
								    "extendsTask": true,
								    "numberPrefix": "%s",
								    "groupName": "%s",
								    "fields": [{"label": "Note", "type": "TEXT", "required": false}],
								    "form": [{"name": "Details", "fields": ["Note"]}],
								    "list": {"columns": ["Note"], "sortField": "Note", "sortDirection": "ASC"},
								    "access": []
								  }],
								  "catalogs": [{
								    "name": "%s",
								    "items": [{
								      "name": "%s",
								      "detail": "A request",
								      "questions": [{"label": "%s", "type": "TEXT", "required": true}],
								      "fulfillment": %s
								    }]
								  }]
								}
								""".formatted(code, name, name, table, prefix, group, catalog, item, question, fulfillment)))
				.andExpect(status().isOk());
	}

	private void assign(MockHttpSession admin, String groupName, String username) throws Exception {
		String groups = getJson(admin, "/api/directory/groups");
		String groupId = first(com.jayway.jsonpath.JsonPath.read(groups, "$[?(@.name == '" + groupName + "')].id"));
		mockMvc.perform(put("/api/directory/groups/" + groupId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"" + username + "\"],\"roles\":[]}"))
				.andExpect(status().isOk());
	}

	private String person(String name, String email, String username) {
		return """
				{"displayName":"%s","email":"%s","username":"%s","password":"person12345","active":true,"roles":["EMPLOYEE"]}
				""".formatted(name, email, username);
	}

	private String tableId(String json, String label) {
		return first(com.jayway.jsonpath.JsonPath.read(json, "$[?(@.label == '" + label + "')].id"));
	}

	private String first(List<String> values) {
		return values.get(0);
	}

	private String getJson(MockHttpSession session, String path) throws Exception {
		return mockMvc.perform(get(path).session(session))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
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
