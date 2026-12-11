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
class DirectoryTest {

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
	void adminStaffsPeopleAndRolesStayInsideTheInstance() throws Exception {
		MockHttpSession admin = login("abc", "admin", "admin123");
		mockMvc.perform(get("/api/auth/me").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.roles[?(@ == 'ADMIN')]").exists());

		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "displayName": "Alex River",
								  "email": "alex@harbor.test",
								  "username": "alex",
								  "password": "alex12345",
								  "active": true,
								  "roles": ["EMPLOYEE"]
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("alex"));

		MockHttpSession operator = operator();
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Second Co",
								  "instanceName": "Second Production",
								  "adminUsername": "alex",
								  "adminPassword": "second12345",
								  "adminDisplayName": "Second Alex",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());

		login("abc", "alex", "alex12345");
		login("second_production", "alex", "second12345");

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"missing\",\"username\":\"alex\",\"password\":\"alex12345\"}"))
				.andExpect(status().isUnauthorized());

		MvcResult group = mockMvc.perform(post("/api/directory/groups")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Staffing Desk\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String groupId = com.jayway.jsonpath.JsonPath.read(group.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(put("/api/directory/groups/" + groupId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"alex\"],\"roles\":[\"HR_AGENT\"]}"))
				.andExpect(status().isOk());

		MockHttpSession alex = login("abc", "alex", "alex12345");
		mockMvc.perform(get("/api/auth/me").session(alex))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.roles[?(@ == 'HR_AGENT')]").exists());
		mockMvc.perform(get("/api/directory/people").session(alex))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/directory/people/" + personId(admin, "alex"))
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "displayName": "Alex River",
								  "email": "alex@harbor.test",
								  "username": "alex",
								  "active": false,
								  "roles": ["EMPLOYEE"]
								}
								"""))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"abc\",\"username\":\"alex\",\"password\":\"alex12345\"}"))
				.andExpect(status().isForbidden());
	}

	private String personId(MockHttpSession admin, String username) throws Exception {
		MvcResult people = mockMvc.perform(get("/api/directory/people").session(admin))
				.andExpect(status().isOk())
				.andReturn();
		java.util.List<String> ids = com.jayway.jsonpath.JsonPath.read(
				people.getResponse().getContentAsString(),
				"$[?(@.username == '" + username + "')].id");
		return ids.get(0);
	}

	private MockHttpSession operator() throws Exception {
		MvcResult result = mockMvc.perform(post("/api/operator/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"operator\",\"password\":\"operator123\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private MockHttpSession login(String instance, String username, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"" + instance + "\",\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
