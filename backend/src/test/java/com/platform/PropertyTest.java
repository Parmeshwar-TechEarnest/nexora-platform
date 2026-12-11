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

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PropertyTest {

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
	void anAdminSetsPropertiesAndPromotesThem() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		MvcResult production = mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Property Harbor",
								  "instanceName": "Property Harbor Production",
								  "adminUsername": "property.admin",
								  "adminPassword": "property12345",
								  "adminDisplayName": "Property Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String productionId = com.jayway.jsonpath.JsonPath.read(production.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/operator/instances/" + productionId + "/development")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "instanceName": "Property Harbor Development",
								  "adminUsername": "property.dev",
								  "adminPassword": "property12345",
								  "adminDisplayName": "Property Developer"
								}
								"""))
				.andExpect(status().isOk());

		MockHttpSession dev = login("/api/auth/login", "property_harbor_development", "property.dev", "property12345");
		mockMvc.perform(get("/api/properties").session(dev))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.name == 'mail.from')].value", hasItem("notifications@localhost")))
				.andExpect(jsonPath("$[?(@.name == 'mail.enabled')].value", hasItem("true")));
		mockMvc.perform(put("/api/properties")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"mail.from","value":"desk@property.test","description":"Address notifications are sent from"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.value").value("desk@property.test"));
		mockMvc.perform(put("/api/properties")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"company.motto","value":"Be useful","description":"Shown to the company"}
								"""))
				.andExpect(status().isOk());
		mockMvc.perform(put("/api/properties")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Bad Name","value":"no","description":""}
								"""))
				.andExpect(status().isBadRequest());

		mockMvc.perform(post("/api/directory/people")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"Property Employee","email":"employee@property.test","username":"property.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								"""))
				.andExpect(status().isOk());
		MockHttpSession employee = login("/api/auth/login", "property_harbor_development", "property.employee", "person12345");
		mockMvc.perform(get("/api/properties").session(employee)).andExpect(status().isForbidden());

		MvcResult captured = mockMvc.perform(post("/api/update-sets")
						.session(dev)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Property promotion"}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String setId = com.jayway.jsonpath.JsonPath.read(captured.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/update-sets/" + setId + "/capture").session(dev))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.changes[?(@.target == 'company.motto')].kind", hasItem("PROPERTY")));

		MockHttpSession live = login("/api/auth/login", "property_harbor_production", "property.admin", "property12345");
		mockMvc.perform(get("/api/properties").session(live))
				.andExpect(jsonPath("$[?(@.name == 'mail.from')].value", hasItem("notifications@localhost")));
		mockMvc.perform(post("/api/update-sets/" + setId + "/import").session(live)).andExpect(status().isOk());
		mockMvc.perform(get("/api/properties").session(live))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.name == 'mail.from')].value", hasItem("desk@property.test")))
				.andExpect(jsonPath("$[?(@.name == 'company.motto')].value", hasItem("Be useful")));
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
