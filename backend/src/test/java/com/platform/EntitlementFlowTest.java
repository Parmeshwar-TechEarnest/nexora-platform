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

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class EntitlementFlowTest {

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
	void aCompanyCannotAddPeoplePastItsLimit() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Seat Harbor", "seat.admin", "[\"HRSD\"]");
		create(operator, "Seat Other", "other.seat", "[\"HRSD\"]");

		String seatId = instanceId(body(getJson(operator, "/api/operator/instances")), "seat_harbor");
		mockMvc.perform(put("/api/operator/instances/" + seatId + "/people-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"peopleLimit\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("People limit must be at least 1"));
		mockMvc.perform(put("/api/operator/instances/" + seatId + "/people-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"peopleLimit\":2}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.peopleLimit").value(2));

		MockHttpSession admin = login("/api/auth/login", "seat_harbor", "seat.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "seat_other", "other.seat", "harbor12345");
		person(admin, "Seat One", "one@seat.test", "seat.one");
		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"Seat Two","email":"two@seat.test","username":"seat.two","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("This company can have 2 people"));
		person(other, "Other Person", "person@other-seat.test", "other.person");

		mockMvc.perform(get("/api/directory/people-count").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.peopleLimit").value(2))
				.andExpect(jsonPath("$.peopleCount").value(2));
		mockMvc.perform(get("/api/directory/people-count").session(other))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.peopleLimit").value(nullValue()))
				.andExpect(jsonPath("$.peopleCount").value(2));
		MockHttpSession employee = login("/api/auth/login", "seat_other", "other.person", "person12345");
		mockMvc.perform(get("/api/directory/people-count").session(employee))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("Only an admin can manage people and groups"));

		String listed = body(getJson(operator, "/api/operator/instances"));
		Object otherLimit = com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.slug == 'seat_other')].peopleLimit");
		if (otherLimit instanceof List<?> limits) {
			assertNull(limits.get(0));
		} else {
			assertNull(otherLimit);
		}

		mockMvc.perform(put("/api/operator/instances/" + seatId + "/people-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"peopleLimit\":1}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.peopleLimit").value(1));
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"instanceSlug":"seat_harbor","username":"seat.one","password":"person12345"}
								"""))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("This company is over its people limit"));
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"instanceSlug":"seat_harbor","username":"seat.admin","password":"harbor12345"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("seat.admin"));

		mockMvc.perform(put("/api/operator/instances/" + seatId + "/people-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"peopleLimit\":2}"))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"instanceSlug":"seat_harbor","username":"seat.one","password":"person12345"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("seat.one"));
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
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.peopleLimit").value(nullValue()));
	}

	private void person(MockHttpSession admin, String name, String email, String username) throws Exception {
		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"%s","email":"%s","username":"%s","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								""".formatted(name, email, username)))
				.andExpect(status().isOk());
	}

	private String instanceId(String json, String slug) {
		Object value = com.jayway.jsonpath.JsonPath.read(json, "$[?(@.slug == '" + slug + "')].id");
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
