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

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BaseExitTest {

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
	void aVisitorLogDefinedAsDataRunsOnTwoCustomers() throws Exception {
		try (Stream<Path> files = Files.walk(Path.of("src", "main", "java"))) {
			assertFalse(files.anyMatch(file -> file.getFileName().toString().toLowerCase().contains("visitor")),
					"The visitor log is data and owns no Java class");
		}

		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/packages")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content(packageBody()))
				.andExpect(status().isOk());
		createInstance(operator, "Gateway Harbor", "gateway");
		createInstance(operator, "Atrium Harbor", "atrium");

		MockHttpSession admin = login("/api/auth/login", "gateway_harbor_production", "gateway.admin", "gateway12345");
		mockMvc.perform(post("/api/applications/VISITLOG/install").session(admin)).andExpect(status().isOk());
		String ownerId = person(admin, "Gateway Owner", "owner@gateway.test", "gateway.owner", "EMPLOYEE");
		String otherId = person(admin, "Gateway Other", "other@gateway.test", "gateway.other", "EMPLOYEE");
		person(admin, "Gateway Desk", "desk@gateway.test", "gateway.desk", "RECEPTIONIST");
		assign(admin, "Front desk", "gateway.desk");

		String tables = getJson(admin, "/api/tables");
		String hostTable = tableId(tables, "Host");
		String visitTable = tableId(tables, "Visitor log");

		MockHttpSession owner = login("/api/auth/login", "gateway_harbor_production", "gateway.owner", "person12345");
		MockHttpSession other = login("/api/auth/login", "gateway_harbor_production", "gateway.other", "person12345");
		MockHttpSession desk = login("/api/auth/login", "gateway_harbor_production", "gateway.desk", "person12345");

		String catalogs = getJson(owner, "/api/catalogs");
		String expect = first(com.jayway.jsonpath.JsonPath.read(catalogs, "$[?(@.name == 'Front desk visits')].items[?(@.name == 'Expect a visitor')].id"));
		mockMvc.perform(post("/api/catalogs/items/" + expect + "/submit")
						.session(owner)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"answers":{"Visitor name":"Ada","Visit date":"2031-03-04"},"comment":"Ada joins the review"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fulfillment.length()").value(1));
		String fulfillmentTable = tableId(getJson(admin, "/api/tables"), "Fulfillment");
		mockMvc.perform(get("/api/tables/" + fulfillmentTable).session(owner)).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/tables/" + fulfillmentTable + "/records").session(desk))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].values.short_description").value("Welcome the visitor"));

		String northHost = record(desk, hostTable, "{\"values\":{\"host_name\":\"Owner North\",\"department\":\"Finance\"}}");
		String southHost = record(desk, hostTable, "{\"values\":{\"host_name\":\"Other South\",\"department\":\"Legal\"}}");
		mockMvc.perform(post("/api/tables/" + hostTable + "/records")
						.session(owner)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"host_name\":\"Owner Slip\"}}"))
				.andExpect(status().isForbidden());

		String firstVisit = record(desk, visitTable, visit("Ada first", "Ada", northHost, ownerId, "2031-03-04", "Expected"));
		record(desk, visitTable, visit("Ada second", "Ada", northHost, ownerId, "2031-03-05", "Expected"));
		String thirdVisit = record(desk, visitTable, visit("Bo first", "Bo", southHost, otherId, "2031-03-06", "Expected"));
		mockMvc.perform(post("/api/tables/" + visitTable + "/records")
						.session(owner)
						.contentType(MediaType.APPLICATION_JSON)
						.content(visit("Owner slip", "Zed", northHost, ownerId, "2031-03-07", "Expected")))
				.andExpect(status().isForbidden());

		List<String> ownerTables = com.jayway.jsonpath.JsonPath.read(getJson(owner, "/api/tables"), "$[*].label");
		assertTrue(ownerTables.contains("Visitor log"), "The employee reaches the visitor log from the navigator");
		assertTrue(ownerTables.contains("Host"));
		List<String> deskTables = com.jayway.jsonpath.JsonPath.read(getJson(desk, "/api/tables"), "$[*].label");
		assertTrue(deskTables.contains("Visitor log") && deskTables.contains("Host"));
		List<String> ownerVisits = com.jayway.jsonpath.JsonPath.read(getJson(owner, "/api/tables/" + visitTable + "/records"), "$[*].values.short_description");
		assertEquals(List.of("Ada first", "Ada second"), ownerVisits.stream().sorted().toList());
		mockMvc.perform(get("/api/tables/" + visitTable + "/records/" + thirdVisit).session(owner)).andExpect(status().isNotFound());
		mockMvc.perform(put("/api/tables/" + visitTable + "/records/" + firstVisit)
						.session(owner)
						.contentType(MediaType.APPLICATION_JSON)
						.content(visit("Ada first", "Ada", northHost, ownerId, "2031-03-04", "Arrived")))
				.andExpect(status().isForbidden());
		assertEquals(3, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(desk, "/api/tables/" + visitTable + "/records"), "$")).size());

		mockMvc.perform(put("/api/tables/" + visitTable + "/records/" + firstVisit)
						.session(desk)
						.contentType(MediaType.APPLICATION_JSON)
						.content(visit("Ada first", "Ada", northHost, ownerId, "2031-03-04", "Arrived")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.visit_status").value("Arrived"));
		assertEquals("Arrived", com.jayway.jsonpath.JsonPath.<String>read(
				getJson(owner, "/api/tables/" + visitTable + "/records/" + firstVisit), "$.values.visit_status"));

		String related = getJson(desk, "/api/tables/" + hostTable + "/records/" + northHost + "/related");
		assertEquals(List.of("Previous visits"), com.jayway.jsonpath.JsonPath.read(related, "$[*].label"));
		List<String> previous = com.jayway.jsonpath.JsonPath.read(related, "$[0].records[*].values.short_description");
		assertEquals(List.of("Ada first", "Ada second"), previous.stream().sorted().toList());
		String southRelated = getJson(desk, "/api/tables/" + hostTable + "/records/" + southHost + "/related");
		assertEquals(List.of("Bo first"), com.jayway.jsonpath.JsonPath.read(southRelated, "$[0].records[*].values.short_description"));

		mockMvc.perform(get("/api/notifications").session(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].subject").value("Visitor: Ada"));
		mockMvc.perform(get("/api/notifications").session(other))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].body").value("Bo is at reception"));

		String clocks = getJson(desk, "/api/tables/" + visitTable + "/records/" + firstVisit + "/slas");
		assertEquals(List.of("Visit open for a business day"), com.jayway.jsonpath.JsonPath.read(clocks, "$[*].name"));
		assertNull(first(com.jayway.jsonpath.JsonPath.read(clocks, "$[*].breachedAt")));
		Instant started = Instant.parse(first(com.jayway.jsonpath.JsonPath.read(clocks, "$[*].startedAt")));
		Instant breachAt = Instant.parse(first(com.jayway.jsonpath.JsonPath.read(clocks, "$[*].breachAt")));
		assertTrue(Duration.between(started, breachAt).toMinutes() >= 480, "One business day is eight working hours");

		MockHttpSession atriumAdmin = login("/api/auth/login", "atrium_harbor_production", "atrium.admin", "atrium12345");
		assertFalse(getJson(atriumAdmin, "/api/tables").contains("Visitor log"));
		mockMvc.perform(post("/api/applications/VISITLOG/install").session(atriumAdmin)).andExpect(status().isOk());
		String atriumTables = getJson(atriumAdmin, "/api/tables");
		String atriumVisits = tableId(atriumTables, "Visitor log");
		String atriumHosts = tableId(atriumTables, "Host");
		assertEquals(0, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(atriumAdmin, "/api/tables/" + atriumVisits + "/records"), "$")).size());
		assertEquals(0, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(atriumAdmin, "/api/tables/" + atriumHosts + "/records"), "$")).size());
		assertEquals(0, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(atriumAdmin, "/api/notifications"), "$")).size());
		assertNotNull(atriumVisits);
		assertFalse(atriumVisits.equals(visitTable));
		mockMvc.perform(get("/api/tables/" + visitTable + "/records").session(atriumAdmin)).andExpect(status().isNotFound());
	}

	private String visit(String summary, String visitor, String host, String openedFor, String date, String status) {
		return """
				{"values":{"short_description":"%s","state":"Open","visitor_name":"%s","host":"%s","opened_for":"%s","visit_date":"%s","visit_status":"%s"}}
				""".formatted(summary, visitor, host, openedFor, date, status);
	}

	private String record(MockHttpSession session, String tableId, String body) throws Exception {
		return com.jayway.jsonpath.JsonPath.read(mockMvc.perform(post("/api/tables/" + tableId + "/records")
						.session(session)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private void createInstance(MockHttpSession operator, String client, String prefix) throws Exception {
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "%s",
								  "instanceName": "%s Production",
								  "adminUsername": "%s.admin",
								  "adminPassword": "%s12345",
								  "adminDisplayName": "%s Admin",
								  "products": ["VISITLOG"]
								}
								""".formatted(client, client, prefix, prefix, prefix)))
				.andExpect(status().isOk());
	}

	private String packageBody() {
		return """
				{
				  "code": "VISITLOG",
				  "name": "Visitor log",
				  "description": "Visitors, hosts, and the front desk",
				  "roles": [{"code": "RECEPTIONIST", "name": "Receptionist"}],
				  "tables": [
				    {
				      "label": "Host",
				      "extendsTask": false,
				      "groupName": "Front desk",
				      "fields": [
				        {"label": "Host name", "type": "TEXT", "required": true},
				        {"label": "Department", "type": "TEXT", "required": false}
				      ],
				      "form": [{"name": "Host", "fields": ["Host name", "Department"]}],
				      "list": {"columns": ["Host name", "Department"], "sortField": "Host name", "sortDirection": "ASC"},
				      "access": [
				        {"operation": "READ", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "EMPLOYEE"},
				        {"operation": "CREATE", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "RECEPTIONIST"},
				        {"operation": "READ", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "RECEPTIONIST"},
				        {"operation": "WRITE", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "RECEPTIONIST"}
				      ],
				      "related": [{"label": "Previous visits", "relatedTable": "Visitor log", "referenceField": "Host"}]
				    },
				    {
				      "label": "Visitor log",
				      "extendsTask": true,
				      "numberPrefix": "VIS",
				      "groupName": "Front desk",
				      "fields": [
				        {"label": "Visitor name", "type": "TEXT", "required": true},
				        {"label": "Host", "type": "REFERENCE", "required": false, "referenceTable": "Host"},
				        {"label": "Visit date", "type": "DATE", "required": false},
				        {"label": "Visit status", "type": "CHOICE", "required": false, "choices": ["Expected", "Arrived", "Left"]}
				      ],
				      "form": [
				        {"name": "Visit", "fields": ["Short description", "Visitor name", "Host", "Opened for", "Visit date", "Visit status", "State"]},
				        {"name": "Notes", "fields": ["Comments", "Work notes"]}
				      ],
				      "list": {"columns": ["Number", "Visitor name", "Host", "Visit date", "Visit status", "State"], "sortField": "Visit date", "sortDirection": "DESC"},
				      "access": [
				        {"operation": "READ", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "EMPLOYEE"},
				        {"operation": "READ", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "EMPLOYEE", "rowCondition": "OPENED_FOR_ME"},
				        {"operation": "CREATE", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "RECEPTIONIST"},
				        {"operation": "READ", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "RECEPTIONIST"},
				        {"operation": "WRITE", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "RECEPTIONIST"}
				      ]
				    }
				  ],
				  "notifications": [
				    {
				      "name": "Visitor at reception",
				      "detail": "Tell the host a visitor is here",
				      "subject": "Visitor: {Visitor name}",
				      "body": "{Visitor name} is at reception"
				    }
				  ],
				  "flows": [
				    {
				      "name": "Tell the host",
				      "detail": "On a new visit, notify the host",
				      "table": "Visitor log",
				      "when": "AFTER_INSERT",
				      "steps": [{"action": "NOTIFY", "notification": "Visitor at reception", "recipientField": "Opened for"}]
				    }
				  ],
				  "slas": [
				    {
				      "name": "Visit open for a business day",
				      "detail": "Breaches when a visit is still open after one business day",
				      "table": "Visitor log",
				      "startField": "State",
				      "startValue": "Open",
				      "durationMinutes": 480,
				      "schedule": "BUSINESS"
				    }
				  ],
				  "catalogs": [{
				    "name": "Front desk visits",
				    "items": [{
				      "name": "Expect a visitor",
				      "detail": "Tell the front desk who is coming",
				      "questions": [
				        {"label": "Visitor name", "type": "TEXT", "required": true},
				        {"label": "Visit date", "type": "DATE", "required": true}
				      ],
				      "fulfillment": [{"shortDescription": "Welcome the visitor", "assignmentGroup": "Front desk"}]
				    }]
				  }]
				}
				""";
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

	private void assign(MockHttpSession admin, String groupName, String username) throws Exception {
		String groups = getJson(admin, "/api/directory/groups");
		String groupId = first(com.jayway.jsonpath.JsonPath.read(groups, "$[?(@.name == '" + groupName + "')].id"));
		mockMvc.perform(put("/api/directory/groups/" + groupId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"" + username + "\"],\"roles\":[]}"))
				.andExpect(status().isOk());
	}

	private String tableId(String json, String label) {
		return first(com.jayway.jsonpath.JsonPath.read(json, "$[?(@.label == '" + label + "')].id"));
	}

	private <T> T first(List<T> values) {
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
