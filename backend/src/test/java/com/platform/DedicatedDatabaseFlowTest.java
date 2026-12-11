package com.platform;

import com.platform.config.EmbeddedDatabase;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.DataTableRepository;
import com.platform.tenancy.TenantDatabaseService;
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

import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DedicatedDatabaseFlowTest {

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) {
		EmbeddedDatabase.start();
		registry.add("spring.datasource.url", () -> System.getProperty("spring.datasource.url"));
		registry.add("spring.datasource.username", () -> "postgres");
		registry.add("spring.datasource.password", () -> "");
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantDatabaseService tenantDatabases;

	@Autowired
	private CustomerInstanceRepository instanceRepository;

	@Autowired
	private DataTableRepository tableRepository;

	@Test
	void aNewCompanyCanUseItsOwnDatabaseWhileSharedCompaniesStayPut() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");

		MvcResult sharedCreated = mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Shared Co",
								  "instanceName": "Shared Co",
								  "adminUsername": "shared.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Shared Admin",
								  "products": ["ITSM"],
								  "dedicatedDatabase": false
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.databaseName").value(nullValue()))
				.andReturn();
		String sharedBody = sharedCreated.getResponse().getContentAsString();
		assertNull(com.jayway.jsonpath.JsonPath.read(sharedBody, "$.databaseName"));

		MvcResult dedicatedCreated = mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Dedicated Co",
								  "instanceName": "Dedicated Co",
								  "adminUsername": "dedicated.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Dedicated Admin",
								  "products": ["ITSM"],
								  "dedicatedDatabase": true
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.databaseName").value("platform_co_dedicated_co"))
				.andReturn();
		String dedicatedBody = dedicatedCreated.getResponse().getContentAsString();
		String dedicatedId = com.jayway.jsonpath.JsonPath.read(dedicatedBody, "$.id");
		String databaseName = com.jayway.jsonpath.JsonPath.read(dedicatedBody, "$.databaseName");
		assertEquals("platform_co_dedicated_co", databaseName);

		UUID dedicatedUuid = UUID.fromString(dedicatedId);
		assertEquals(databaseName, instanceRepository.findById(dedicatedUuid).orElseThrow().getDatabaseName());

		MockHttpSession admin = login("/api/auth/login", "dedicated_co", "dedicated.admin", "harbor12345");
		String taskId = tableId(body(getJson(admin, "/api/tables")), "Task");
		String taskStorage = tableRepository.findById(UUID.fromString(taskId)).orElseThrow().getStorageName();
		Integer onDedicated = tenantDatabases.forInstance(dedicatedUuid).queryForObject(
				"""
				SELECT COUNT(*) FROM information_schema.tables
				WHERE table_schema = 'public' AND table_name = ?
				""",
				Integer.class,
				taskStorage
		);
		Integer onShared = tenantDatabases.shared().queryForObject(
				"""
				SELECT COUNT(*) FROM information_schema.tables
				WHERE table_schema = 'public' AND table_name = ?
				""",
				Integer.class,
				taskStorage
		);
		assertEquals(1, onDedicated);
		assertEquals(0, onShared);

		mockMvc.perform(post("/api/applications/ITSM/install").session(admin)).andExpect(status().isOk());
		String callerId = person(admin, "Dedicated Caller", "caller@dedicated.test", "dedicated.caller");
		String incidentTable = tableId(body(getJson(admin, "/api/tables")), "Incident");
		String incidentStorage = tableRepository.findById(UUID.fromString(incidentTable)).orElseThrow().getStorageName();
		MvcResult opened = mockMvc.perform(post("/api/tables/" + incidentTable + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"Dedicated DB proof"}}
								""".formatted(callerId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.short_description").value("Dedicated DB proof"))
				.andReturn();
		String recordId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
		Integer rows = tenantDatabases.forInstance(dedicatedUuid).queryForObject(
				"SELECT COUNT(*) FROM \"" + incidentStorage + "\" WHERE id = ?::uuid AND instance_id = ?::uuid",
				Integer.class,
				recordId,
				dedicatedId
		);
		assertEquals(1, rows);
		String sharedName = instanceRepository.findBySlug("shared_co").orElseThrow().getDatabaseName();
		assertTrue(sharedName == null || sharedName.isBlank());
	}

	private String person(MockHttpSession admin, String name, String email, String username) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"%s","email":"%s","username":"%s","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								""".formatted(name, email, username)))
				.andExpect(status().isOk())
				.andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private MockHttpSession login(String path, String slug, String username, String password) throws Exception {
		String body = slug == null
				? """
				{"username":"%s","password":"%s"}
				""".formatted(username, password)
				: """
				{"instanceSlug":"%s","username":"%s","password":"%s"}
				""".formatted(slug, username, password);
		MvcResult result = mockMvc.perform(post(path)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andReturn();
		MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
		assertNotNull(session);
		return session;
	}

	private String body(MvcResult result) throws Exception {
		return result.getResponse().getContentAsString();
	}

	private MvcResult getJson(MockHttpSession session, String path) throws Exception {
		return mockMvc.perform(get(path).session(session)).andExpect(status().isOk()).andReturn();
	}

	private String tableId(String tablesJson, String label) {
		Object matched = com.jayway.jsonpath.JsonPath.read(tablesJson, "$[?(@.label == '" + label + "')].id");
		if (matched instanceof java.util.List<?> ids && !ids.isEmpty()) {
			return ids.get(0).toString();
		}
		throw new AssertionError("Missing table " + label);
	}

}
