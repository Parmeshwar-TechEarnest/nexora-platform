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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PasswordFlowTest {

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
	void anAdminOrThePersonCanSetANewPassword() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Password Harbor", "password.admin");
		create(operator, "Password Other", "other.password");
		MockHttpSession admin = login("/api/auth/login", "password_harbor", "password.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "password_other", "other.password", "harbor12345");
		MvcResult created = mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"Password Employee","email":"employee@password.test","username":"password.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.password").doesNotExist())
				.andReturn();
		String personId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
		String person = """
				{"displayName":"Password Employee","email":"employee@password.test","username":"password.employee","active":true,"roles":["EMPLOYEE"],"password":"%s"}
				""";

		mockMvc.perform(put("/api/directory/people/" + personId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(person.formatted("short")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Enter a password of at least 8 characters"));
		mockMvc.perform(put("/api/directory/people/" + personId)
						.session(other)
						.contentType(MediaType.APPLICATION_JSON)
						.content(person.formatted("harbor98765")))
				.andExpect(status().isNotFound());
		mockMvc.perform(put("/api/directory/people/" + personId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(person.formatted("harbor98765")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.password").doesNotExist());
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"password_harbor\",\"username\":\"password.employee\",\"password\":\"person12345\"}"))
				.andExpect(status().isUnauthorized());
		MockHttpSession employee = login("/api/auth/login", "password_harbor", "password.employee", "harbor98765");

		mockMvc.perform(put("/api/auth/password")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"wrong-pass\",\"newPassword\":\"person98765\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("The current password is wrong"));
		mockMvc.perform(put("/api/auth/password")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"harbor98765\",\"newPassword\":\"short\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Enter a password of at least 8 characters"));
		mockMvc.perform(put("/api/auth/password")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"harbor98765\",\"newPassword\":\"harbor98765\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Choose a different password"));
		mockMvc.perform(put("/api/auth/password")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"harbor98765\",\"newPassword\":\"person98765\"}"))
				.andExpect(status().isNoContent())
				.andExpect(content().string(""));
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"password_harbor\",\"username\":\"password.employee\",\"password\":\"harbor98765\"}"))
				.andExpect(status().isUnauthorized());
		login("/api/auth/login", "password_harbor", "password.employee", "person98765");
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
