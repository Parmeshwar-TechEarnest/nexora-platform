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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HrsdFlowTest {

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
	void installedHrsdOpensACaseFromThePackage() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Ledger Harbor", "ledger.admin");
		create(operator, "Quay Harbor", "quay.admin");

		MockHttpSession admin = login("/api/auth/login", "ledger_harbor", "ledger.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/HRSD/install").session(admin)).andExpect(status().isOk());

		String tables = body(getJson(admin, "/api/tables"));
		String caseTable = tableId(tables, "HR case");
		String centerTable = tableId(tables, "Center");
		mockMvc.perform(get("/api/tables/" + centerTable + "/records").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3));

		String employeeId = person(admin, "Ledger Employee", "employee@ledger.test", "ledger.employee", "EMPLOYEE");
		String otherId = person(admin, "Ledger Other", "other@ledger.test", "ledger.other", "EMPLOYEE");
		person(admin, "Ledger Agent", "agent@ledger.test", "ledger.agent", "HR_AGENT");
		String general = groupId(admin, "HR General");
		mockMvc.perform(put("/api/directory/groups/" + general)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"ledger.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());

		MockHttpSession employee = login("/api/auth/login", "ledger_harbor", "ledger.employee", "person12345");
		MockHttpSession other = login("/api/auth/login", "ledger_harbor", "ledger.other", "person12345");
		MockHttpSession agent = login("/api/auth/login", "ledger_harbor", "ledger.agent", "person12345");

		mockMvc.perform(post("/api/tables/" + caseTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content(caseBody(otherId, general, "General", "Letter for a bank", "Please confirm my employment.", null)))
				.andExpect(status().isForbidden());

		MvcResult opened = mockMvc.perform(post("/api/tables/" + caseTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content(caseBody(employeeId, general, "General", "Letter for a bank", "Please confirm my employment.", null)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("HRC0001001"))
				.andExpect(jsonPath("$.values.confidential").value("false"))
				.andReturn();
		String caseId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/notifications").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].subject").value("HR case HRC0001001 is open"));
		mockMvc.perform(get("/api/tables/" + caseTable + "/records/" + caseId + "/slas").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].name").value("Reply within two business days"));

		mockMvc.perform(put("/api/tables/" + caseTable + "/records/" + caseId)
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content(caseBody(employeeId, general, "General", "Letter for a bank", "Please confirm my employment.", "{\"state\":\"Closed\",\"comments\":\"Thank you\",\"work_notes\":\"I should not see this\"}")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.comments").value("Thank you"))
				.andExpect(jsonPath("$.values.work_notes").doesNotExist());

		mockMvc.perform(put("/api/tables/" + caseTable + "/records/" + caseId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content(caseBody(employeeId, general, "General", "Letter for a bank", "Please confirm my employment.", "{\"state\":\"Open\",\"work_notes\":\"Drafting the letter\"}")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.work_notes").value("Drafting the letter"));

		mockMvc.perform(get("/api/tables/" + caseTable + "/records/" + caseId).session(other))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/tables/" + caseTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content(caseBody(employeeId, general, "Employee relations", "A private concern", "Please keep this confidential.", null)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.confidential").value("true"));

		String catalogs = body(getJson(employee, "/api/catalogs"));
		String payroll = first(com.jayway.jsonpath.JsonPath.read(catalogs, "$[?(@.name == 'HR services')].items[?(@.name == 'Payroll question')].id"));
		mockMvc.perform(post("/api/catalogs/items/" + payroll + "/submit")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"answers\":{\"What do you need\":\"My last payslip\"},\"comment\":\"Payslip\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fulfillment.length()").value(1));
		String fulfillment = tableId(body(getJson(admin, "/api/tables")), "Fulfillment");
		mockMvc.perform(get("/api/tables/" + fulfillment).session(employee)).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/tables/" + fulfillment + "/records").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].values.short_description").value("Answer the payroll question"));

		MvcResult onboarding = mockMvc.perform(post("/api/tables/" + caseTable + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(caseBody(employeeId, general, "General", "Onboarding", "Onboarding for Ledger Employee", null)))
				.andExpect(status().isOk())
				.andReturn();
		String parentId = com.jayway.jsonpath.JsonPath.read(onboarding.getResponse().getContentAsString(), "$.id");
		for (String task : List.of("Complete HR profile", "Set up payroll", "Manager welcome", "Facilities request")) {
			mockMvc.perform(post("/api/tables/" + caseTable + "/records")
							.session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content(caseBody(employeeId, general, "General", task, task + " for Ledger Employee", "{\"parent\":\"" + parentId + "\"}")))
					.andExpect(status().isOk());
		}
		List<Object> children = com.jayway.jsonpath.JsonPath.read(
				body(getJson(admin, "/api/tables/" + caseTable + "/records")),
				"$[?(@.values.parent == '" + parentId + "')].id"
		);
		assertEquals(4, children.size());

		MockHttpSession quay = login("/api/auth/login", "quay_harbor", "quay.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/HRSD/install").session(quay)).andExpect(status().isOk());
		mockMvc.perform(get("/api/tables/" + caseTable).session(quay)).andExpect(status().isNotFound());
		String quayCases = tableId(body(getJson(quay, "/api/tables")), "HR case");
		mockMvc.perform(get("/api/tables/" + quayCases + "/records").session(quay))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	private String caseBody(String openedFor, String groupId, String center, String subject, String description, String extra) {
		String tail = extra == null ? "" : "," + extra.substring(1, extra.length() - 1);
		return """
				{"values":{"opened_for":"%s","assignment_group":"%s","center":"%s","short_description":"%s","description":"%s","confidential":"false"%s}}
				""".formatted(openedFor, groupId, center, subject, description, tail);
	}

	private String groupId(MockHttpSession admin, String name) throws Exception {
		return first(com.jayway.jsonpath.JsonPath.read(body(getJson(admin, "/api/directory/groups")), "$[?(@.name == '" + name + "')].id"));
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
