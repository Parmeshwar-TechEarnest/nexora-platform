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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class InstanceManagerTest {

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
	void operatorCreatesAnInstanceAndTheClientAdminInstallsHrsd() throws Exception {
		MockHttpSession operator = login("/api/operator/login", "operator", "operator123");

		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Northwind",
								  "instanceName": "Northwind Production",
								  "adminUsername": "northwind.admin",
								  "adminPassword": "northwind123",
								  "adminDisplayName": "Northwind Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.clientName").value("Northwind"))
				.andExpect(jsonPath("$.slug").value("northwind_production"))
				.andExpect(jsonPath("$.adminUsername").value("northwind.admin"))
				.andExpect(jsonPath("$.products[0]").value("HRSD"));

		MockHttpSession admin = login("/api/auth/login", "northwind_production", "northwind.admin", "northwind123");

		mockMvc.perform(get("/api/applications").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(11))
				.andExpect(jsonPath("$[0].code").value("HRSD"))
				.andExpect(jsonPath("$[0].installed").value(false))
				.andExpect(jsonPath("$[0].licensed").value(true));

		mockMvc.perform(post("/api/applications/ITSM/install").session(admin))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/applications/HRSD/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.installed").value(true));

		MockHttpSession employee = login("/api/auth/login", "abc", "employee", "employee123");
		mockMvc.perform(get("/api/applications").session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void aClientCannotOpenAnotherInstanceOrAnUnlicensedProduct() throws Exception {
		MockHttpSession operator = login("/api/operator/login", "operator", "operator123");
		createClient(operator, "Lumen", "Lumen Production", "lumen.admin", "lumen12345", "Lumen Admin", "HRSD");
		createClient(operator, "Pike", "Pike Production", "pike.admin", "pike12345", "Pike Admin", "ITSM");

		MockHttpSession lumen = login("/api/auth/login", "lumen_production", "lumen.admin", "lumen12345");
		MvcResult table = mockMvc.perform(post("/api/tables")
						.session(lumen)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "Workspace",
								  "label": "Visitor log",
								  "groupName": "Employees",
								  "fields": [{"label": "Name", "type": "TEXT", "required": true}]
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String tableId = com.jayway.jsonpath.JsonPath.read(table.getResponse().getContentAsString(), "$.id");

		MockHttpSession pike = login("/api/auth/login", "pike_production", "pike.admin", "pike12345");
		mockMvc.perform(get("/api/tables/" + tableId).session(pike))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables").session(pike))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].label").value("Task"));
		mockMvc.perform(post("/api/applications/HRSD/install").session(pike))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/applications/ITSM/install").session(pike))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(4));
		mockMvc.perform(post("/api/applications/HRSD/install").session(lumen))
				.andExpect(status().isOk());
	}

	private String createClient(
			MockHttpSession operator,
			String client,
			String instance,
			String username,
			String password,
			String displayName,
			String product
	) throws Exception {
		MvcResult created = mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "%s",
								  "instanceName": "%s",
								  "adminUsername": "%s",
								  "adminPassword": "%s",
								  "adminDisplayName": "%s",
								  "products": ["%s"]
								}
								""".formatted(client, instance, username, password, displayName, product)))
				.andExpect(status().isOk())
				.andReturn();
		return com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
	}

	private MockHttpSession login(String path, String username, String password) throws Exception {
		return login(path, null, username, password);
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
