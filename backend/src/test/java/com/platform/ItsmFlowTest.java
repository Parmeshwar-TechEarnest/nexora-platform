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
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ItsmFlowTest {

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
	void anEmployeeReportsAnIncidentToTheServiceDesk() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Desk Harbor", "desk.admin", "[\"ITSM\"]");
		create(operator, "Other Harbor", "other.admin", "[\"HRSD\"]");

		MockHttpSession blocked = login("/api/auth/login", "other_harbor", "other.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/ITSM/install").session(blocked))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("IT Service Management is not included in the subscription"));

		MockHttpSession admin = login("/api/auth/login", "desk_harbor", "desk.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/ITSM/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(4));

		String tables = body(getJson(admin, "/api/tables"));
		String incidentTable = tableId(tables, "Incident");
		String desk = groupId(admin, "Service Desk");
		String employeeId = person(admin, "Desk Employee", "employee@desk.test", "desk.employee", "EMPLOYEE");
		person(admin, "Desk Other", "other@desk.test", "desk.other", "EMPLOYEE");
		person(admin, "Desk Agent", "agent@desk.test", "desk.agent", "IT_AGENT");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"desk.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());

		MockHttpSession employee = login("/api/auth/login", "desk_harbor", "desk.employee", "person12345");
		MockHttpSession other = login("/api/auth/login", "desk_harbor", "desk.other", "person12345");
		MockHttpSession agent = login("/api/auth/login", "desk_harbor", "desk.agent", "person12345");

		MvcResult opened = mockMvc.perform(post("/api/tables/" + incidentTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"Laptop will not start","description":"The laptop is dark."}}
								""".formatted(employeeId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("INC0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andReturn();
		String incidentId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId).session(other))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/notifications").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].subject").value("Incident INC0001001 is open"));
		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId + "/slas").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].name").value("Reply within one business day"))
				.andExpect(jsonPath("$[0].breachAt").isNotEmpty());

		mockMvc.perform(put("/api/tables/" + incidentTable + "/records/" + incidentId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","assignment_group":"%s","short_description":"Laptop will not start","description":"The laptop is dark.","state":"In progress","work_notes":"Checking the power supply"}}
								""".formatted(employeeId, desk)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.work_notes").value("Checking the power supply"));
		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId).session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.state").value("In progress"))
				.andExpect(jsonPath("$.values.work_notes").doesNotExist());

		String problemTable = tableId(tables, "Problem");
		MvcResult problem = mockMvc.perform(post("/api/tables/" + problemTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"short_description\":\"Laptops fail to start\",\"cause\":\"Power supply\"}}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("PRB0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andReturn();
		String problemId = com.jayway.jsonpath.JsonPath.read(problem.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(put("/api/tables/" + incidentTable + "/records/" + incidentId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","assignment_group":"%s","short_description":"Laptop will not start","description":"The laptop is dark.","state":"In progress","problem":"%s"}}
								""".formatted(employeeId, desk, problemId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.problem").value(problemId));
		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId).session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.problem").value(problemId));
		mockMvc.perform(get("/api/tables/" + problemTable + "/records/" + problemId).session(employee))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/tables/" + problemTable + "/records/" + problemId + "/related").session(agent))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].label").value("Incidents"))
				.andExpect(jsonPath("$[0].records[0].values.number").value("INC0001001"));

		String catalogs = body(getJson(employee, "/api/catalogs"));
		String item = first(com.jayway.jsonpath.JsonPath.read(catalogs, "$[?(@.name == 'IT services')].items[?(@.name == 'Report something broken')].id"));
		mockMvc.perform(post("/api/catalogs/items/" + item + "/submit")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"answers\":{\"What is broken\":\"The printer on the second floor\"}}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fulfillment[0].number").value("INC0001002"));
		String incidents = body(getJson(employee, "/api/tables/" + incidentTable + "/records"));
		String description = first(com.jayway.jsonpath.JsonPath.read(incidents, "$[?(@.values.number == 'INC0001002')].values.description"));
		assertTrue(description.contains("The printer on the second floor"));
	}

	@Test
	void anUpgradeAddsAProblemAndKeepsTheIncident() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Upgrade Harbor", "upgrade.admin", "[\"ITSM\"]");
		installVersion(1, "upgrade_harbor", "upgrade.admin");

		MockHttpSession admin = login("/api/auth/login", "upgrade_harbor", "upgrade.admin", "harbor12345");
		String tables = body(getJson(admin, "/api/tables"));
		String incidentTable = tableId(tables, "Incident");
		String employeeId = person(admin, "Upgrade Employee", "employee@upgrade.test", "upgrade.employee", "EMPLOYEE");
		person(admin, "Upgrade Agent", "agent@upgrade.test", "upgrade.agent", "IT_AGENT");
		String desk = groupId(admin, "Service Desk");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"upgrade.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());

		MockHttpSession employee = login("/api/auth/login", "upgrade_harbor", "upgrade.employee", "person12345");
		MvcResult opened = mockMvc.perform(post("/api/tables/" + incidentTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"opened_for":"%s","short_description":"Monitor stays dark","description":"No picture."}}
								""".formatted(employeeId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("INC0001001"))
				.andReturn();
		String incidentId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(post("/api/applications/ITSM/upgrade").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(4));

		String upgraded = body(getJson(admin, "/api/tables"));
		String problemTable = tableId(upgraded, "Problem");
		mockMvc.perform(get("/api/tables/" + incidentTable + "/records/" + incidentId).session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("INC0001001"))
				.andExpect(jsonPath("$.values.short_description").value("Monitor stays dark"));

		MockHttpSession agent = login("/api/auth/login", "upgrade_harbor", "upgrade.agent", "person12345");
		mockMvc.perform(post("/api/tables/" + problemTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"short_description\":\"Dark screens\"}}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("PRB0001001"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk));
		mockMvc.perform(get("/api/tables/" + problemTable + "/records").session(employee))
				.andExpect(status().isForbidden());
		tableId(upgraded, "Change");
		tableId(upgraded, "Knowledge");
	}

	@Test
	void anAgentAsksOnePersonToApproveAChange() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Change Harbor", "change.admin", "[\"ITSM\"]");
		MockHttpSession admin = login("/api/auth/login", "change_harbor", "change.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/ITSM/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(4));

		String tables = body(getJson(admin, "/api/tables"));
		String changeTable = tableId(tables, "Change");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Change Agent", "agent@change.test", "change.agent", "IT_AGENT");
		String approverId = person(admin, "Change Approver", "approver@change.test", "change.approver", "EMPLOYEE");
		person(admin, "Change Other", "other@change.test", "change.other", "EMPLOYEE");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"change.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());

		MockHttpSession agent = login("/api/auth/login", "change_harbor", "change.agent", "person12345");
		MockHttpSession approver = login("/api/auth/login", "change_harbor", "change.approver", "person12345");
		MockHttpSession other = login("/api/auth/login", "change_harbor", "change.other", "person12345");

		MvcResult opened = mockMvc.perform(post("/api/tables/" + changeTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Replace the mail server","approver":"%s"}}
								""".formatted(approverId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("CHG0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andExpect(jsonPath("$.values.decision").value(""))
				.andReturn();
		String changeId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/tables/" + changeTable + "/records/" + changeId).session(approver))
				.andExpect(status().isForbidden());

		MvcResult waiting = mockMvc.perform(get("/api/approvals").session(approver))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].flowName").value("Ask for approval"))
				.andExpect(jsonPath("$[0].decision").value("PENDING"))
				.andReturn();
		String approvalId = com.jayway.jsonpath.JsonPath.read(waiting.getResponse().getContentAsString(), "$[0].id");
		mockMvc.perform(post("/api/approvals/" + approvalId + "/decide")
						.session(other)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"decision\":\"APPROVED\"}"))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/approvals/" + approvalId + "/decide")
						.session(approver)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"decision\":\"APPROVED\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.decision").value("APPROVED"));
		mockMvc.perform(get("/api/tables/" + changeTable + "/records/" + changeId).session(agent))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("CHG0001001"))
				.andExpect(jsonPath("$.values.decision").value("Approved"));

		MvcResult second = mockMvc.perform(post("/api/tables/" + changeTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Move the file share","approver":"%s"}}
								""".formatted(approverId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("CHG0001002"))
				.andReturn();
		String secondId = com.jayway.jsonpath.JsonPath.read(second.getResponse().getContentAsString(), "$.id");
		String pendingId = first(com.jayway.jsonpath.JsonPath.read(
				body(mockMvc.perform(get("/api/approvals").session(approver)).andExpect(status().isOk()).andReturn()),
				"$[?(@.decision == 'PENDING')].id"
		));
		mockMvc.perform(post("/api/approvals/" + pendingId + "/decide")
						.session(approver)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"decision\":\"REJECTED\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.decision").value("REJECTED"));
		mockMvc.perform(get("/api/tables/" + changeTable + "/records/" + secondId).session(agent))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.decision").value("Rejected"));
	}

	@Test
	void anEmployeeReadsAPublishedArticle() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Article Harbor", "article.admin", "[\"ITSM\"]");
		MockHttpSession admin = login("/api/auth/login", "article_harbor", "article.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/ITSM/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(4));

		String tables = body(getJson(admin, "/api/tables"));
		String knowledgeTable = tableId(tables, "Knowledge");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Article Agent", "agent@article.test", "article.agent", "IT_AGENT");
		person(admin, "Article Employee", "employee@article.test", "article.employee", "EMPLOYEE");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"article.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());

		MockHttpSession agent = login("/api/auth/login", "article_harbor", "article.agent", "person12345");
		MockHttpSession employee = login("/api/auth/login", "article_harbor", "article.employee", "person12345");
		MvcResult draft = mockMvc.perform(post("/api/tables/" + knowledgeTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"How to restart a laptop","description":"Hold the power button."}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("KB0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.published").value("No"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andReturn();
		String articleId = com.jayway.jsonpath.JsonPath.read(draft.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/tables/" + knowledgeTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Employee draft","description":"Hidden."}}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/tables/" + knowledgeTable + "/records/" + articleId).session(employee))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables/" + knowledgeTable + "/records").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(put("/api/tables/" + knowledgeTable + "/records/" + articleId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"How to restart a laptop","description":"Hold the power button.","state":"Open","published":"Yes","assignment_group":"%s","work_notes":"Reviewed"}}
								""".formatted(desk)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.published").value("Yes"));
		mockMvc.perform(get("/api/tables/" + knowledgeTable + "/records/" + articleId).session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("KB0001001"))
				.andExpect(jsonPath("$.values.short_description").value("How to restart a laptop"))
				.andExpect(jsonPath("$.values.description").value("Hold the power button."))
				.andExpect(jsonPath("$.values.work_notes").doesNotExist());
	}

	private void installVersion(int versionNumber, String slug, String username) {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			CustomerInstance instance = instanceRepository.findBySlug(slug).orElseThrow();
			PlatformUser admin = userRepository.findByInstanceIdAndUsername(instance.getId(), username).orElseThrow();
			admin.getInstance().getId();
			packageInstaller.apply(new PlatformPrincipal(admin, Set.of("ADMIN")), instance, versionRepository.findByCodeAndVersionNumber("ITSM", versionNumber).orElseThrow());
			InstalledApplication installed = new InstalledApplication();
			installed.setId(UUID.randomUUID());
			installed.setInstance(instance);
			installed.setCode("ITSM");
			installed.setInstalledAt(Instant.now());
			installed.setVersionNumber(versionNumber);
			installedRepository.save(installed);
		});
	}

	private void create(MockHttpSession operator, String name, String admin, String products) throws Exception {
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
								  "products": %s
								}
								""".formatted(name, name, admin, name + " Admin", products)))
				.andExpect(status().isOk());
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

	private String groupId(MockHttpSession admin, String name) throws Exception {
		return first(com.jayway.jsonpath.JsonPath.read(body(getJson(admin, "/api/directory/groups")), "$[?(@.name == '" + name + "')].id"));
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
