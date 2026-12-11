package com.platform;

import com.platform.config.EmbeddedDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ImportSetTest {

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
	void anImportSetStagesRowsMapsColumnsAndRecordsEachFailure() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Import Harbor",
								  "instanceName": "Import Harbor Production",
								  "adminUsername": "import.admin",
								  "adminPassword": "import12345",
								  "adminDisplayName": "Import Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());
		MockHttpSession admin = login("/api/auth/login", "import_harbor_production", "import.admin", "import12345");
		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"Import Employee","email":"employee@import.test","username":"import.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								"""))
				.andExpect(status().isOk());
		String cargo = com.jayway.jsonpath.JsonPath.read(mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "Warehouse",
								  "label": "Cargo",
								  "groupName": "Employees",
								  "fields": [
								    {"label": "Name", "type": "TEXT", "required": true},
								    {"label": "Weight", "type": "NUMBER", "required": false}
								  ]
								}
								"""))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.id");

		MockHttpSession employee = login("/api/auth/login", "import_harbor_production", "import.employee", "person12345");
		mockMvc.perform(post("/api/import-sets")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Cargo load\",\"targetTableId\":\"" + cargo + "\"}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("Only an admin can import rows"));

		MvcResult created = mockMvc.perform(post("/api/import-sets")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Cargo load\",\"targetTableId\":\"" + cargo + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targetLabel").value("Cargo"))
				.andReturn();
		String setId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
		String staged = mockMvc.perform(post("/api/import-sets/" + setId + "/rows")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"rows":[
								  {"Guest":"Ada","Kilos":"12"},
								  {"Guest":"Bea","Kilos":"nope"},
								  {"Guest":"","Kilos":"4"}
								]}
								"""))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		assertEquals(3, ((List<?>) com.jayway.jsonpath.JsonPath.read(staged, "$.rows")).size());
		assertEquals("Ada", com.jayway.jsonpath.JsonPath.read(staged, "$.rows[0].values.Guest"));

		mockMvc.perform(put("/api/import-sets/" + setId + "/map")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"columns":[{"source":"Guest","target":"Deck"}]}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Unknown field Deck"));

		mockMvc.perform(put("/api/import-sets/" + setId + "/map")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"columns":[
								  {"source":"Guest","target":"Name"},
								  {"source":"Kilos","target":"Weight"}
								]}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.columns[?(@.source == 'Guest')].target").value("name"))
				.andExpect(jsonPath("$.columns[?(@.source == 'Kilos')].target").value("weight"));

		String ran = mockMvc.perform(post("/api/import-sets/" + setId + "/run").session(admin))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		List<?> failures = com.jayway.jsonpath.JsonPath.read(ran, "$.results[?(@.status == 'FAILED')].message");
		assertEquals(2, failures.size());
		assertTrue(failures.contains("Weight must be a number"));
		assertTrue(failures.contains("Name is required"));
		List<?> loaded = com.jayway.jsonpath.JsonPath.read(ran, "$.results[?(@.status == 'LOADED')].recordId");
		assertEquals(1, loaded.size());
		assertNotNull(loaded.get(0));

		mockMvc.perform(post("/api/import-sets/" + setId + "/run").session(admin)).andExpect(status().isOk());
		String records = getJson(admin, "/api/tables/" + cargo + "/records");
		assertEquals(1, ((List<?>) com.jayway.jsonpath.JsonPath.read(records, "$")).size());
		String recordId = first(com.jayway.jsonpath.JsonPath.read(records, "$[?(@.values.name == 'Ada')].id"));
		mockMvc.perform(get("/api/tables/" + cargo + "/records/" + recordId).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.name").value("Ada"))
				.andExpect(jsonPath("$.values.weight").value("12"));
		mockMvc.perform(get("/api/tables/" + cargo + "/records/" + recordId).session(employee))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("You cannot open this table"));

		MvcResult uploaded = mockMvc.perform(multipart("/api/tables/" + cargo + "/records/" + recordId + "/attachments")
						.file(new MockMultipartFile("file", "note.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8)))
						.session(admin))
				.andExpect(status().isOk())
				.andReturn();
		String attachmentId = com.jayway.jsonpath.JsonPath.read(uploaded.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/tables/" + cargo + "/records/" + recordId + "/attachments/" + attachmentId).session(employee))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Other Import",
								  "instanceName": "Other Import Production",
								  "adminUsername": "other.import",
								  "adminPassword": "other12345",
								  "adminDisplayName": "Other Import",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());
		MockHttpSession other = login("/api/auth/login", "other_import_production", "other.import", "other12345");
		mockMvc.perform(get("/api/import-sets/" + setId).session(other)).andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables/" + cargo + "/records/" + recordId).session(other)).andExpect(status().isNotFound());
	}

	private String getJson(MockHttpSession session, String path) throws Exception {
		return mockMvc.perform(get(path).session(session))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
	}

	private <T> T first(List<T> values) {
		return values.get(0);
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
