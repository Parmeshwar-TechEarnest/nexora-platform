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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CustomerFlowTest {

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
	void theServiceDeskRecordsACustomerCase() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Client Harbor", "client.admin", "[\"CUST\"]");
		create(operator, "Plain Client", "plain.client", "[\"HRSD\"]");

		MockHttpSession blocked = login("/api/auth/login", "plain_client", "plain.client", "harbor12345");
		mockMvc.perform(post("/api/applications/CUST/install").session(blocked))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("Customer Service is not included in the subscription"));

		MockHttpSession admin = login("/api/auth/login", "client_harbor", "client.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/CUST/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1));

		String caseTable = tableId(body(getJson(admin, "/api/tables")), "Customer case");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Client Agent", "agent@client.test", "client.agent", "IT_AGENT");
		person(admin, "Client Employee", "employee@client.test", "client.employee", "EMPLOYEE");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"client.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());

		MockHttpSession agent = login("/api/auth/login", "client_harbor", "client.agent", "person12345");
		MockHttpSession employee = login("/api/auth/login", "client_harbor", "client.employee", "person12345");
		mockMvc.perform(post("/api/tables/" + caseTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Need a replacement printer"}}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Customer is required"));
		MvcResult opened = mockMvc.perform(post("/api/tables/" + caseTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Need a replacement printer","customer":"Northwind"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("CASE0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.short_description").value("Need a replacement printer"))
				.andExpect(jsonPath("$.values.customer").value("Northwind"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andReturn();
		String caseId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/tables/" + caseTable + "/records/" + caseId).session(employee))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/tables/" + caseTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Another request","customer":"Northwind"}}
								"""))
				.andExpect(status().isForbidden());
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
