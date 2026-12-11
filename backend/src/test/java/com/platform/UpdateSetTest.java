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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UpdateSetTest {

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
	void aDevelopmentInstancePromotesConfigurationToProduction() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/packages")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content(packageBody()))
				.andExpect(status().isOk());

		MvcResult production = mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Promote Harbor",
								  "instanceName": "Promote Harbor Production",
								  "adminUsername": "promote.admin",
								  "adminPassword": "promote12345",
								  "adminDisplayName": "Promote Admin",
								  "products": ["PROMOTE"]
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.environment").value("PRODUCTION"))
				.andExpect(jsonPath("$.clientName").value("Promote Harbor"))
				.andExpect(jsonPath("$.products[0]").value("PROMOTE"))
				.andReturn();
		String productionJson = production.getResponse().getContentAsString();
		String productionId = com.jayway.jsonpath.JsonPath.read(productionJson, "$.id");

		MvcResult development = mockMvc.perform(post("/api/operator/instances/" + productionId + "/development")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "instanceName": "Promote Harbor Development",
								  "adminUsername": "promote.dev",
								  "adminPassword": "promote12345",
								  "adminDisplayName": "Promote Developer"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.environment").value("DEVELOPMENT"))
				.andExpect(jsonPath("$.clientName").value("Promote Harbor"))
				.andExpect(jsonPath("$.products[0]").value("PROMOTE"))
				.andReturn();
		assertEquals(
				com.jayway.jsonpath.JsonPath.read(productionJson, "$.products").toString(),
				com.jayway.jsonpath.JsonPath.read(development.getResponse().getContentAsString(), "$.products").toString()
		);

		MockHttpSession dev = login("/api/auth/login", "promote_harbor_development", "promote.dev", "promote12345");
		mockMvc.perform(post("/api/applications/PROMOTE/install").session(dev)).andExpect(status().isOk());
		String desk = tableId(getJson(dev, "/api/tables"), "Desk log");
		mockMvc.perform(post("/api/tables/" + desk + "/fields")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"fields":[{"label":"Window","type":"TEXT","required":false}]}
								"""))
				.andExpect(status().isOk());
		com.jayway.jsonpath.DocumentContext list = com.jayway.jsonpath.JsonPath.parse(getJson(dev, "/api/tables/" + desk + "/list"));
		list.set("$.sortDirection", "DESC");
		mockMvc.perform(put("/api/tables/" + desk + "/list")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content(list.jsonString()))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/tables/" + desk + "/access-rules")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"operation":"DELETE","decision":"DENY","subjectKind":"ROLE","roleName":"EMPLOYEE"}
								"""))
				.andExpect(status().isOk());

		MvcResult createdSet = mockMvc.perform(post("/api/update-sets")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Desk promotion"}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String setId = com.jayway.jsonpath.JsonPath.read(createdSet.getResponse().getContentAsString(), "$.id");
		String captured = mockMvc.perform(post("/api/update-sets/" + setId + "/capture").session(dev))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		List<?> kinds = com.jayway.jsonpath.JsonPath.read(captured, "$.changes[*].kind");
		assertTrue(kinds.contains("DICTIONARY"));
		assertTrue(kinds.contains("FORM"));
		assertTrue(kinds.contains("LIST"));
		assertTrue(kinds.contains("ACCESS"));
		assertTrue(kinds.contains("FLOW"));
		assertTrue(kinds.contains("CATALOG"));

		MockHttpSession prod = login("/api/auth/login", "promote_harbor_production", "promote.admin", "promote12345");
		assertEquals(0, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(prod, "/api/tables"), "$[?(@.label == 'Desk log')]")).size());
		mockMvc.perform(post("/api/update-sets/" + setId + "/import").session(prod)).andExpect(status().isOk());

		String importedDesk = tableId(getJson(prod, "/api/tables"), "Desk log");
		List<?> formFields = com.jayway.jsonpath.JsonPath.read(getJson(prod, "/api/tables/" + importedDesk + "/form"), "$.sections[*].fields[*]");
		assertTrue(formFields.contains("window"));
		mockMvc.perform(get("/api/tables/" + importedDesk + "/list").session(prod))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sortDirection").value("DESC"));
		List<?> denied = com.jayway.jsonpath.JsonPath.read(
				getJson(prod, "/api/tables/" + importedDesk + "/access-rules"),
				"$[?(@.operation == 'DELETE' && @.decision == 'DENY')].operation"
		);
		assertEquals(1, denied.size());
		assertEquals(1, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(prod, "/api/catalogs"), "$[?(@.name == 'Front desk')]")).size());

		mockMvc.perform(post("/api/tables/" + importedDesk + "/records")
						.session(prod)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"A late desk","note":"Late","state":"Open"}}
								"""))
				.andExpect(status().isOk());
		assertEquals("Late", first(com.jayway.jsonpath.JsonPath.read(getJson(prod, "/api/notifications"), "$[?(@.name == 'Desk note')].body")));

		MvcResult broken = mockMvc.perform(post("/api/update-sets")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Missing table"}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String brokenId = com.jayway.jsonpath.JsonPath.read(broken.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/update-sets/" + brokenId + "/changes")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"kind":"FORM","target":"Missing desk","detail":"{\\"sections\\":[{\\"name\\":\\"Details\\",\\"fields\\":[\\"note\\"]}]}"}
								"""))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/update-sets/" + brokenId + "/import").session(prod))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("The table Missing desk does not exist on this instance"));
		assertEquals(0, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(prod, "/api/tables"), "$[?(@.label == 'Missing desk')]")).size());
		assertEquals("DESC", com.jayway.jsonpath.JsonPath.read(getJson(prod, "/api/tables/" + importedDesk + "/list"), "$.sortDirection"));

		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Other Harbor",
								  "instanceName": "Other Harbor Production",
								  "adminUsername": "other.admin",
								  "adminPassword": "other12345",
								  "adminDisplayName": "Other Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());
		MockHttpSession other = login("/api/auth/login", "other_harbor_production", "other.admin", "other12345");
		mockMvc.perform(post("/api/update-sets/" + setId + "/import").session(other))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("An update set from another customer is refused"));
	}

	private String packageBody() {
		return """
				{
				  "code": "PROMOTE",
				  "name": "Promote",
				  "description": "A desk request that can move from development to production",
				  "tables": [
				    {
				      "label": "Desk log",
				      "extendsTask": true,
				      "numberPrefix": "DSK",
				      "groupName": "Employees",
				      "fields": [
				        {"label": "Note", "type": "TEXT", "required": true}
				      ],
				      "form": [
				        {"name": "Details", "fields": ["Note"]}
				      ],
				      "list": {"columns": ["Note"], "sortField": "Note", "sortDirection": "ASC"},
				      "access": []
				    }
				  ],
				  "notifications": [
				    {"name": "Desk note", "detail": "Tell the person who opened the desk", "subject": "Desk ready", "body": "{Note}"}
				  ],
				  "flows": [
				    {
				      "name": "Tell the opener",
				      "detail": "Send the note to the person who opened the desk",
				      "table": "Desk log",
				      "when": "AFTER_INSERT",
				      "steps": [
				        {"action": "NOTIFY", "notification": "Desk note", "recipientField": "Opened by"}
				      ]
				    }
				  ],
				  "catalogs": [
				    {
				      "name": "Front desk",
				      "items": [
				        {
				          "name": "Ask for a desk",
				          "detail": "Request a desk for a visitor",
				          "questions": [
				            {"label": "When", "type": "TEXT", "required": false}
				          ],
				          "fulfillment": [
				            {"shortDescription": "Set up the desk", "assignmentGroup": "Employees"}
				          ]
				        }
				      ]
				    }
				  ]
				}
				""";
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
