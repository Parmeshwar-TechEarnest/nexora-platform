package com.platform;

import com.platform.applications.PackageInstaller;
import com.platform.auth.PlatformPrincipal;
import com.platform.config.EmbeddedDatabase;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.InstalledApplication;
import com.platform.domain.InstalledApplicationRepository;
import com.platform.domain.PackageVersionRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HrDocumentTest {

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
	private PlatformTransactionManager transactionManager;

	@Autowired
	private CustomerInstanceRepository instanceRepository;

	@Autowired
	private PlatformUserRepository userRepository;

	@Autowired
	private PackageVersionRepository versionRepository;

	@Autowired
	private PackageInstaller packageInstaller;

	@Autowired
	private InstalledApplicationRepository installedRepository;

	@Test
	void anUpgradeAddsTemplatesAndALetterUsesTheProfile() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Letter Harbor",
								  "instanceName": "Letter Harbor",
								  "adminUsername": "letter.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Letter Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());
		installVersion(2);

		MockHttpSession admin = login("/api/auth/login", "letter_harbor", "letter.admin", "harbor12345");
		String tables = body(getJson(admin, "/api/tables"));
		String caseTable = tableId(tables, "HR case");
		String profileTable = tableId(tables, "Employee profile");
		String employeeId = person(admin, "Letter Employee", "employee@letter.test", "letter.employee", "EMPLOYEE");
		person(admin, "Letter Other", "other@letter.test", "letter.other", "EMPLOYEE");
		String agentId = person(admin, "Letter Agent", "agent@letter.test", "letter.agent", "HR_AGENT");

		MvcResult opened = mockMvc.perform(post("/api/tables/" + caseTable + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","center":"General","short_description":"Employment letter","description":"Need a letter"}}
								""".formatted(employeeId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("HRC0001001"))
				.andReturn();
		String caseId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(post("/api/applications/HRSD/upgrade").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(13));
		mockMvc.perform(get("/api/tables/" + caseTable + "/records/" + caseId).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("HRC0001001"))
				.andExpect(jsonPath("$.values.short_description").value("Employment letter"));

		String upgradedTables = body(getJson(admin, "/api/tables"));
		String templateTable = tableId(upgradedTables, "Document template");
		String documentTable = tableId(upgradedTables, "Generated document");
		String templateRows = body(getJson(admin, "/api/tables/" + templateTable + "/records"));
		List<String> names = com.jayway.jsonpath.JsonPath.read(templateRows, "$[*].values.name");
		assertEquals(Set.of(
				"Employment verification",
				"Offer",
				"Experience letter",
				"Relieving letter",
				"Salary structure summary",
				"No objection certificate"
		), new HashSet<>(names));
		String templateId = first(com.jayway.jsonpath.JsonPath.read(templateRows, "$[?(@.values.name == 'Employment verification')].id"));

		MockHttpSession agent = login("/api/auth/login", "letter_harbor", "letter.agent", "person12345");
		MockHttpSession employee = login("/api/auth/login", "letter_harbor", "letter.employee", "person12345");
		MockHttpSession other = login("/api/auth/login", "letter_harbor", "letter.other", "person12345");
		mockMvc.perform(post("/api/tables/" + profileTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"Letter Employee","department":"Finance","job":"Analyst","location":"Pune","start_date":"2026-01-15","manager":"Letter Admin"}}
								""".formatted(employeeId)))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/tables/" + caseTable + "/records/" + caseId + "/documents")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"templateId\":\"" + templateId + "\"}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("You cannot generate a letter"));

		MvcResult letter = mockMvc.perform(post("/api/tables/" + caseTable + "/records/" + caseId + "/documents")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"templateId\":\"" + templateId + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("DOC0001001"))
				.andExpect(jsonPath("$.values.subject").value("Employment verification for Letter Employee"))
				.andExpect(jsonPath("$.values.body", containsString("Analyst")))
				.andExpect(jsonPath("$.values.body", containsString("Finance")))
				.andExpect(jsonPath("$.values.body", containsString("2026-01-15")))
				.andExpect(jsonPath("$.values.body", containsString("Pune")))
				.andExpect(jsonPath("$.values.body", containsString("HRC0001001")))
				.andExpect(jsonPath("$.values.opened_for").value(employeeId))
				.andExpect(jsonPath("$.values.opened_by").value(agentId))
				.andExpect(jsonPath("$.values.hr_case").value(caseId))
				.andReturn();
		String documentId = com.jayway.jsonpath.JsonPath.read(letter.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/tables/" + documentTable + "/records/" + documentId).session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.subject").value("Employment verification for Letter Employee"))
				.andExpect(jsonPath("$.values.body", containsString("Analyst")))
				.andExpect(jsonPath("$.values.template").doesNotExist());
		mockMvc.perform(get("/api/tables/" + documentTable + "/records/" + documentId).session(other))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables/" + caseTable + "/records/" + caseId + "/related").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.label == 'Letters')].records[0].id").value(documentId));

		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Fresh Harbor",
								  "instanceName": "Fresh Harbor",
								  "adminUsername": "fresh.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Fresh Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());
		MockHttpSession fresh = login("/api/auth/login", "fresh_harbor", "fresh.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/HRSD/install").session(fresh))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(13));
		String freshTables = body(getJson(fresh, "/api/tables"));
		String freshTemplates = body(getJson(fresh, "/api/tables/" + tableId(freshTables, "Document template") + "/records"));
		List<String> freshNames = com.jayway.jsonpath.JsonPath.read(freshTemplates, "$[*].values.name");
		assertEquals(6, freshNames.size());
	}

	private void installVersion(int versionNumber) {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			CustomerInstance instance = instanceRepository.findBySlug("letter_harbor").orElseThrow();
			PlatformUser admin = userRepository.findByInstanceIdAndUsername(instance.getId(), "letter.admin").orElseThrow();
			admin.getInstance().getId();
			packageInstaller.apply(new PlatformPrincipal(admin, Set.of("ADMIN")), instance, versionRepository.findByCodeAndVersionNumber("HRSD", versionNumber).orElseThrow());
			InstalledApplication installed = new InstalledApplication();
			installed.setId(UUID.randomUUID());
			installed.setInstance(instance);
			installed.setCode("HRSD");
			installed.setInstalledAt(Instant.now());
			installed.setVersionNumber(versionNumber);
			installedRepository.save(installed);
		});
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
