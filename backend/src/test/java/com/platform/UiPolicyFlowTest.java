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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UiPolicyFlowTest {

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
	void aFormRuleChangesWhatASaveRequires() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Policy Harbor", "policy.admin");
		create(operator, "Policy Other", "other.policy");
		MockHttpSession admin = login("/api/auth/login", "policy_harbor", "policy.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "policy_other", "other.policy", "harbor12345");
		String tableId = table(admin);
		String otherTable = table(other);

		mockMvc.perform(post("/api/tables/" + tableId + "/ui-policies")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"whenField\":\"category\",\"whenValue\":\"Access\",\"thenField\":\"category\",\"effect\":\"REQUIRE\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Choose a different field to change"));
		mockMvc.perform(post("/api/tables/" + tableId + "/ui-policies")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"whenField\":\"category\",\"whenValue\":\"Access\",\"thenField\":\"detail\",\"effect\":\"MAYBE\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Choose hide, require, or read-only"));
		mockMvc.perform(post("/api/tables/" + tableId + "/ui-policies")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"whenField\":\"category\",\"whenValue\":\"Access\",\"thenField\":\"detail\",\"effect\":\"REQUIRE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.effect").value("REQUIRE"))
				.andExpect(jsonPath("$.conditions.length()").value(1));

		save(admin, tableId, "Hardware", "Laptop", "").andExpect(status().isOk());
		save(admin, tableId, "Access", "Laptop", "")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Detail is required"));
		save(admin, tableId, "Access", "Laptop", "Cable").andExpect(status().isOk());

		mockMvc.perform(post("/api/tables/" + tableId + "/ui-policies")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"whenField\":\"category\",\"whenValue\":\"Hardware\",\"thenField\":\"title\",\"effect\":\"HIDE\"}"))
				.andExpect(status().isOk());
		save(admin, tableId, "Hardware", "", "").andExpect(status().isOk());
		save(admin, tableId, "Access", "", "Cable")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Title is required"));

		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"Policy Employee","email":"employee@policy.test","username":"policy.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								"""))
				.andExpect(status().isOk());
		MockHttpSession employee = login("/api/auth/login", "policy_harbor", "policy.employee", "person12345");
		mockMvc.perform(post("/api/tables/" + tableId + "/ui-policies")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"whenField\":\"category\",\"whenValue\":\"Access\",\"thenField\":\"detail\",\"effect\":\"REQUIRE\"}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("Only an admin can change the form"));
		mockMvc.perform(post("/api/tables/" + tableId + "/access-rules")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"operation\":\"READ\",\"decision\":\"ALLOW\",\"subjectKind\":\"ROLE\",\"roleName\":\"EMPLOYEE\"}"))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/tables/" + tableId + "/ui-policies").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
		mockMvc.perform(get("/api/tables/" + tableId + "/ui-policies").session(other))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables/" + otherTable + "/ui-policies").session(other))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(post("/api/tables/" + tableId + "/ui-policies")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "conditions":[
								    {"field":"category","operator":"is","value":"Access"},
								    {"field":"title","operator":"is","value":"Badge"}
								  ],
								  "thenField":"detail",
								  "effect":"READ_ONLY"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.effect").value("READ_ONLY"))
				.andExpect(jsonPath("$.conditions.length()").value(2));

		MvcResult opened = save(admin, tableId, "Access", "Badge", "Cable").andExpect(status().isOk()).andReturn();
		String recordId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(put("/api/tables/" + tableId + "/records/" + recordId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"title":"Badge","category":"Access","detail":"Changed"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.detail").value("Cable"));
		save(admin, tableId, "Access", "Laptop", "Fresh").andExpect(status().isOk());
	}

	private org.springframework.test.web.servlet.ResultActions save(
			MockHttpSession session,
			String tableId,
			String category,
			String title,
			String detail
	) throws Exception {
		return mockMvc.perform(post("/api/tables/" + tableId + "/records")
				.session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"values":{"title":"%s","category":"%s","detail":"%s"}}
						""".formatted(title, category, detail)));
	}

	private String table(MockHttpSession admin) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "Files",
								  "label": "Policy check",
								  "groupName": "Keepers",
								  "fields": [
								    {"label": "Title", "type": "TEXT", "required": true},
								    {"label": "Category", "type": "CHOICE", "required": false, "choices": ["Hardware", "Access"]},
								    {"label": "Detail", "type": "TEXT", "required": false}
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
