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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ModuleFlagFlowTest {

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
	void aTurnedOffModuleStaysClosedForThatCompany() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Flag Harbor", "flag.admin", "[\"ITSM\"]");
		create(operator, "Flag Other", "other.flag", "[\"ITSM\"]");
		String harborId = instanceId(body(getJson(operator, "/api/operator/instances")), "flag_harbor");

		MockHttpSession admin = login("/api/auth/login", "flag_harbor", "flag.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "flag_other", "other.flag", "harbor12345");
		mockMvc.perform(post("/api/applications/ITSM/install").session(admin)).andExpect(status().isOk());
		mockMvc.perform(post("/api/applications/ITSM/install").session(other)).andExpect(status().isOk());

		String harborTables = body(getJson(admin, "/api/tables"));
		String incidentId = tableId(harborTables, "Incident");
		assertTrue(labels(harborTables).contains("Incident"));
		assertTrue(names(body(getJson(admin, "/api/catalogs"))).contains("IT services"));
		mockMvc.perform(get("/api/tables/" + incidentId).session(admin)).andExpect(status().isOk());

		mockMvc.perform(put("/api/operator/instances/" + harborId + "/module")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"NOPE\",\"enabled\":true}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Unknown product"));
		mockMvc.perform(put("/api/operator/instances/" + harborId + "/module")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"ITSM\",\"enabled\":false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.products", not(hasItem("ITSM"))));

		assertFalse(labels(body(getJson(admin, "/api/tables"))).contains("Incident"));
		assertFalse(names(body(getJson(admin, "/api/catalogs"))).contains("IT services"));
		mockMvc.perform(get("/api/tables/" + incidentId).session(admin))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("IT Service Management is not included in the subscription"));
		mockMvc.perform(get("/api/tables/" + tableId(body(getJson(other, "/api/tables")), "Incident")).session(other))
				.andExpect(status().isOk());

		mockMvc.perform(put("/api/operator/instances/" + harborId + "/module")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"ITSM\",\"enabled\":true}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.products", hasItem("ITSM")));
		assertTrue(labels(body(getJson(admin, "/api/tables"))).contains("Incident"));
		mockMvc.perform(get("/api/tables/" + incidentId).session(admin)).andExpect(status().isOk());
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

	private String instanceId(String json, String slug) {
		return first(com.jayway.jsonpath.JsonPath.read(json, "$[?(@.slug == '" + slug + "')].id"));
	}

	private String tableId(String json, String label) {
		return first(com.jayway.jsonpath.JsonPath.read(json, "$[?(@.label == '" + label + "')].id"));
	}

	private List<String> labels(String json) {
		return com.jayway.jsonpath.JsonPath.read(json, "$[*].label");
	}

	private List<String> names(String json) {
		return com.jayway.jsonpath.JsonPath.read(json, "$[*].name");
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
