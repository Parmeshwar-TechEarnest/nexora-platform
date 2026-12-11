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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PackageInstallTest {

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
	void aPublishedPackageInstallsTablesAndUpgradesWithoutDeletingRows() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/packages")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content(packageBody("Expect a visitor", "Notify the host", "Host notified", "Same day", false)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("LOBBY"))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.tables").value(1))
				.andExpect(jsonPath("$.roles").value(1))
				.andExpect(jsonPath("$.catalogItems").value(1))
				.andExpect(jsonPath("$.flows").value(1))
				.andExpect(jsonPath("$.notifications").value(1))
				.andExpect(jsonPath("$.slas").value(1));

		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Harbor Desk",
								  "instanceName": "Harbor Desk Production",
								  "adminUsername": "harbor.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Harbor Admin",
								  "products": ["LOBBY"]
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.products[0]").value("LOBBY"));

		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Quiet Desk",
								  "instanceName": "Quiet Desk Production",
								  "adminUsername": "quiet.admin",
								  "adminPassword": "quiet12345",
								  "adminDisplayName": "Quiet Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());

		MockHttpSession admin = login("/api/auth/login", "harbor_desk_production", "harbor.admin", "harbor12345");
		MockHttpSession quiet = login("/api/auth/login", "quiet_desk_production", "quiet.admin", "quiet12345");
		mockMvc.perform(post("/api/applications/LOBBY/install").session(quiet))
				.andExpect(status().isForbidden());

		String clerkId = com.jayway.jsonpath.JsonPath.read(mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "displayName": "Harbor Clerk",
								  "email": "clerk@harbor.test",
								  "username": "harbor.clerk",
								  "password": "clerk12345",
								  "active": true,
								  "roles": ["EMPLOYEE"]
								}
								"""))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.id");

		MockHttpSession clerk = login("/api/auth/login", "harbor_desk_production", "harbor.clerk", "clerk12345");
		assertFalse(labels(getJson(clerk, "/api/tables")).contains("Visitor log"));
		assertFalse(codes(getJson(clerk, "/api/applications")).contains("LOBBY"));
		mockMvc.perform(post("/api/applications/LOBBY/install").session(clerk))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/applications/LOBBY/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.installed").value(true))
				.andExpect(jsonPath("$.version").value(1));
		mockMvc.perform(post("/api/applications/LOBBY/install").session(admin))
				.andExpect(status().isConflict());

		assertFalse(codes(getJson(clerk, "/api/applications")).contains("LOBBY"));
		assertFalse(labels(getJson(clerk, "/api/tables")).contains("Visitor log"));

		mockMvc.perform(put("/api/directory/people/" + clerkId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "displayName": "Harbor Clerk",
								  "email": "clerk@harbor.test",
								  "username": "harbor.clerk",
								  "active": true,
								  "roles": ["RECEPTIONIST"]
								}
								"""))
				.andExpect(status().isOk());

		assertTrue(codes(getJson(clerk, "/api/applications")).contains("LOBBY"));
		String tables = getJson(clerk, "/api/tables");
		assertTrue(labels(tables).contains("Visitor log"));
		List<String> ids = com.jayway.jsonpath.JsonPath.read(tables, "$[?(@.label == 'Visitor log')].id");
		String tableId = ids.get(0);

		mockMvc.perform(get("/api/tables/" + tableId + "/form").session(clerk))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sections[0].fields[?(@ == 'visitor')]").exists());
		mockMvc.perform(get("/api/applications/LOBBY/contents").session(clerk))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.catalogItems[0].name").value("Expect a visitor"))
				.andExpect(jsonPath("$.flows[0].name").value("Notify the host"))
				.andExpect(jsonPath("$.notifications[0].name").value("Host notified"))
				.andExpect(jsonPath("$.slas[0].name").value("Same day"));

		mockMvc.perform(post("/api/tables/" + tableId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Ada coming","visitor":"Ada"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("VST0001001"));

		mockMvc.perform(post("/api/operator/packages")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content(packageBody("Expect a visitor", "Notify the host", "Host notified", "Same day", true)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));

		mockMvc.perform(post("/api/applications/LOBBY/upgrade").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));

		mockMvc.perform(get("/api/tables/" + tableId + "/records").session(clerk))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].values.short_description").value("Ada coming"))
				.andExpect(jsonPath("$[0].values.visitor").value("Ada"))
				.andExpect(jsonPath("$[0].values.number").value("VST0001001"));
		mockMvc.perform(get("/api/tables/" + tableId).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fields[?(@.label == 'Badge')]").exists());
		mockMvc.perform(get("/api/applications/LOBBY/contents").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.notifications.length()").value(2))
				.andExpect(jsonPath("$.catalogItems.length()").value(1));
		mockMvc.perform(post("/api/applications/LOBBY/upgrade").session(admin))
				.andExpect(status().isConflict());
	}

	private String packageBody(String catalog, String flow, String notification, String sla, boolean badge) {
		String fields = badge
				? """
				[{"label":"Visitor","type":"TEXT","required":true},{"label":"Badge","type":"TEXT","required":false}]
				"""
				: """
				[{"label":"Visitor","type":"TEXT","required":true}]
				""";
		String notifications = badge
				? """
				[{"name":"%s","detail":"Tell the host"},{"name":"Badge ready","detail":"The badge is ready"}]
				""".formatted(notification)
				: """
				[{"name":"%s","detail":"Tell the host"}]
				""".formatted(notification);
		return """
				{
				  "code": "LOBBY",
				  "name": "Lobby desk",
				  "description": "Visitor records for the front desk.",
				  "roles": [{"code": "RECEPTIONIST", "name": "Receptionist"}],
				  "tables": [{
				    "label": "Visitor log",
				    "extendsTask": true,
				    "numberPrefix": "VST",
				    "groupName": "Front desk",
				    "fields": %s,
				    "form": [{"name": "Details", "fields": ["Number", "Visitor", "Short description"]}],
				    "list": {"columns": ["Number", "Visitor", "Short description"], "sortField": "Number", "sortDirection": "ASC"},
				    "access": [
				      {"operation": "CREATE", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "RECEPTIONIST"},
				      {"operation": "READ", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "RECEPTIONIST"},
				      {"operation": "WRITE", "decision": "ALLOW", "subjectKind": "ROLE", "roleName": "RECEPTIONIST"}
				    ]
				  }],
				  "catalogItems": [{"name": "%s", "detail": "Creates a visitor record"}],
				  "flows": [{"name": "%s", "detail": "On create, notify the host"}],
				  "notifications": %s,
				  "slas": [{"name": "%s", "detail": "Open visits breach after one business day"}]
				}
				""".formatted(fields.trim(), catalog, flow, notifications.trim(), sla);
	}

	private String getJson(MockHttpSession session, String path) throws Exception {
		return mockMvc.perform(get(path).session(session))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
	}

	private List<String> labels(String json) {
		return com.jayway.jsonpath.JsonPath.read(json, "$[*].label");
	}

	private List<String> codes(String json) {
		return com.jayway.jsonpath.JsonPath.read(json, "$[*].code");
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
