package com.platform;

import com.platform.config.EmbeddedDatabase;
import com.sun.net.httpserver.HttpServer;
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

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OutboundFlowTest {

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
	void aSavedIncidentIsSentOnlyToThatCompany() throws Exception {
		List<String> bodies = new CopyOnWriteArrayList<>();
		List<String> secondBodies = new CopyOnWriteArrayList<>();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/hook", exchange -> {
			bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] ok = "{}".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, ok.length);
			exchange.getResponseBody().write(ok);
			exchange.close();
		});
		server.createContext("/second", exchange -> {
			secondBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] ok = "{}".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, ok.length);
			exchange.getResponseBody().write(ok);
			exchange.close();
		});
		server.start();
		try {
			int port = server.getAddress().getPort();
			MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
			create(operator, "Call Harbor", "call.admin", "[\"ITSM\"]");
			create(operator, "Call Other", "other.call", "[\"ITSM\"]");

			MockHttpSession admin = login("/api/auth/login", "call_harbor", "call.admin", "harbor12345");
			MockHttpSession other = login("/api/auth/login", "call_other", "other.call", "harbor12345");
			mockMvc.perform(post("/api/applications/ITSM/install").session(admin)).andExpect(status().isOk());
			mockMvc.perform(post("/api/applications/ITSM/install").session(other)).andExpect(status().isOk());
			String employeeId = person(admin, "Call Employee", "employee@call.test", "call.employee", "EMPLOYEE");
			MockHttpSession employee = login("/api/auth/login", "call_harbor", "call.employee", "person12345");

			mockMvc.perform(get("/api/integration").session(admin))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.address").value(""));
			mockMvc.perform(put("/api/integration").session(employee)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"address\":\"http://127.0.0.1:" + port + "/hook\"}"))
					.andExpect(status().isForbidden());
			mockMvc.perform(put("/api/integration").session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"address\":\"ftp://127.0.0.1/hook\"}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.message").value("The address must start with http:// or https://"));

			String incidentTable = tableId(body(getJson(admin, "/api/tables")), "Incident");
			MvcResult opened = mockMvc.perform(post("/api/tables/" + incidentTable + "/records")
							.session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"values":{"opened_for":"%s","short_description":"Printer jam in the annex"}}
									""".formatted(employeeId)))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.values.number").value("INC0001001"))
					.andReturn();
			String incidentId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
			assertTrue(bodies.isEmpty());

			mockMvc.perform(put("/api/integration").session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"address\":\"http://127.0.0.1:" + port + "/hook\"}"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.address").value("http://127.0.0.1:" + port + "/hook"));
			mockMvc.perform(post("/api/integration/endpoints").session(employee)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"name\":\"Pager\",\"address\":\"http://127.0.0.1:" + port + "/second\"}"))
					.andExpect(status().isForbidden());
			mockMvc.perform(post("/api/integration/endpoints").session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"name\":\"Primary\",\"address\":\"http://127.0.0.1:" + port + "/second\"}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.message").value("Primary is reserved for the integration.address property"));
			MvcResult endpointCreated = mockMvc.perform(post("/api/integration/endpoints").session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"name\":\"Pager\",\"address\":\"http://127.0.0.1:" + port + "/second\"}"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.name").value("Pager"))
					.andReturn();
			String endpointId = com.jayway.jsonpath.JsonPath.read(endpointCreated.getResponse().getContentAsString(), "$.id");

			mockMvc.perform(put("/api/tables/" + incidentTable + "/records/" + incidentId)
							.session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"values":{"opened_for":"%s","state":"Open","short_description":"Printer jam cleared","description":"The ribbon slipped"}}
									""".formatted(employeeId)))
					.andExpect(status().isOk());
			assertTrue(bodies.stream().anyMatch(body -> body.contains("INC0001001") && body.contains("Incident") && body.contains("Printer jam cleared")));
			assertTrue(secondBodies.stream().anyMatch(body -> body.contains("INC0001001") && body.contains("Printer jam cleared")));

			MvcResult calls = getJson(admin, "/api/integration/calls");
			assertTrue(body(calls).contains("\"endpointName\":\"Primary\""));
			assertTrue(body(calls).contains("\"endpointName\":\"Pager\""));
			assertTrue(body(calls).contains("\"succeeded\":true"));
			assertTrue(body(calls).contains("INC0001001"));

			String otherTable = tableId(body(getJson(other, "/api/tables")), "Incident");
			String otherEmployee = person(other, "Other Employee", "employee@other-call.test", "other.employee", "EMPLOYEE");
			mockMvc.perform(post("/api/tables/" + otherTable + "/records")
							.session(other)
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"values":{"opened_for":"%s","short_description":"secretquill ribbon"}}
									""".formatted(otherEmployee)))
					.andExpect(status().isOk());
			assertFalse(bodies.stream().anyMatch(body -> body.contains("secretquill")));
			assertEquals(0, com.jayway.jsonpath.JsonPath.<List<?>>read(body(getJson(other, "/api/integration/calls")), "$").size());

			mockMvc.perform(put("/api/integration").session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"address\":\"http://127.0.0.1:1/hook\"}"))
					.andExpect(status().isOk());
			mockMvc.perform(put("/api/tables/" + incidentTable + "/records/" + incidentId)
							.session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"values":{"opened_for":"%s","state":"Open","short_description":"Printer jam noted","description":"The ribbon slipped"}}
									""".formatted(employeeId)))
					.andExpect(status().isOk());
			MvcResult afterFailure = getJson(admin, "/api/integration/calls");
			assertTrue(body(afterFailure).contains("\"endpointName\":\"Primary\"") && body(afterFailure).contains("\"succeeded\":false"));
			assertTrue(body(afterFailure).contains("\"endpointName\":\"Pager\"") && body(afterFailure).contains("\"succeeded\":true"));

			mockMvc.perform(delete("/api/integration/endpoints/" + endpointId).session(admin))
					.andExpect(status().isOk());
			assertEquals(0, com.jayway.jsonpath.JsonPath.<List<?>>read(body(getJson(admin, "/api/integration/endpoints")), "$").size());

			mockMvc.perform(put("/api/integration").session(admin)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"address\":\"\"}"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.address").value(""));
		} finally {
			server.stop(0);
		}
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
