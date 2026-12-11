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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UatInstanceTest {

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
	void aCustomerRehearsesConfigurationInUatWithoutMovingRows() throws Exception {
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
								  "clientName": "Stage Harbor",
								  "instanceName": "Stage Harbor Production",
								  "adminUsername": "stage.admin",
								  "adminPassword": "stage12345",
								  "adminDisplayName": "Stage Admin",
								  "products": ["REHEARSE"]
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.environment").value("PRODUCTION"))
				.andReturn();
		String productionId = com.jayway.jsonpath.JsonPath.read(production.getResponse().getContentAsString(), "$.id");
		String products = com.jayway.jsonpath.JsonPath.read(production.getResponse().getContentAsString(), "$.products").toString();

		mockMvc.perform(post("/api/operator/instances/" + productionId + "/development")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "instanceName": "Stage Harbor Development",
								  "adminUsername": "stage.dev",
								  "adminPassword": "stage12345",
								  "adminDisplayName": "Stage Developer"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.environment").value("DEVELOPMENT"))
				.andExpect(jsonPath("$.clientName").value("Stage Harbor"));

		MvcResult uat = mockMvc.perform(post("/api/operator/instances/" + productionId + "/uat")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "instanceName": "Stage Harbor UAT",
								  "adminUsername": "stage.uat",
								  "adminPassword": "stage12345",
								  "adminDisplayName": "Stage Pilot"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.environment").value("UAT"))
				.andExpect(jsonPath("$.clientName").value("Stage Harbor"))
				.andExpect(jsonPath("$.slug").value("stage_harbor_uat"))
				.andReturn();
		assertEquals(products, com.jayway.jsonpath.JsonPath.read(uat.getResponse().getContentAsString(), "$.products").toString());
		String uatId = com.jayway.jsonpath.JsonPath.read(uat.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(post("/api/operator/instances/" + uatId + "/uat")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "instanceName": "Stage Harbor Extra",
								  "adminUsername": "stage.extra",
								  "adminPassword": "stage12345",
								  "adminDisplayName": "Stage Extra"
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Create this copy from the production instance"));
		mockMvc.perform(post("/api/operator/instances/" + productionId + "/uat")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "instanceName": "Stage Harbor UAT",
								  "adminUsername": "stage.again",
								  "adminPassword": "stage12345",
								  "adminDisplayName": "Stage Again"
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("An instance with this name already exists"));
		mockMvc.perform(post("/api/operator/instances/" + UUID.randomUUID() + "/uat")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "instanceName": "Missing Harbor UAT",
								  "adminUsername": "missing.uat",
								  "adminPassword": "stage12345",
								  "adminDisplayName": "Missing Pilot"
								}
								"""))
				.andExpect(status().isNotFound());

		MockHttpSession dev = login("/api/auth/login", "stage_harbor_development", "stage.dev", "stage12345");
		mockMvc.perform(post("/api/applications/REHEARSE/install").session(dev)).andExpect(status().isOk());
		String rehearsal = tableId(getJson(dev, "/api/tables"), "Rehearsal");
		mockMvc.perform(post("/api/tables/" + rehearsal + "/records")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Keep this row","state":"Open","note":"Only in development"}}
								"""))
				.andExpect(status().isOk());
		MvcResult captured = mockMvc.perform(post("/api/update-sets")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Rehearsal promotion"}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String setId = com.jayway.jsonpath.JsonPath.read(captured.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/update-sets/" + setId + "/capture").session(dev)).andExpect(status().isOk());

		MockHttpSession pilot = login("/api/auth/login", "stage_harbor_uat", "stage.uat", "stage12345");
		mockMvc.perform(post("/api/update-sets/" + setId + "/import").session(pilot)).andExpect(status().isOk());
		String imported = tableId(getJson(pilot, "/api/tables"), "Rehearsal");
		assertEquals(0, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(pilot, "/api/tables/" + imported + "/records"), "$")).size());

		MockHttpSession live = login("/api/auth/login", "stage_harbor_production", "stage.admin", "stage12345");
		assertEquals(0, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(live, "/api/tables"), "$[?(@.label == 'Rehearsal')]")).size());
		mockMvc.perform(get("/api/tables/" + imported).session(live)).andExpect(status().isNotFound());
	}

	private String packageBody() {
		return """
				{
				  "code": "REHEARSE",
				  "name": "Rehearse",
				  "description": "A table that moves from development to UAT",
				  "tables": [{
				    "label": "Rehearsal",
				    "extendsTask": true,
				    "numberPrefix": "RHR",
				    "groupName": "Employees",
				    "fields": [{"label": "Note", "type": "TEXT", "required": true}],
				    "form": [{"name": "Details", "fields": ["Note"]}],
				    "list": {"columns": ["Note"], "sortField": "Note", "sortDirection": "ASC"},
				    "access": []
				  }]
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
