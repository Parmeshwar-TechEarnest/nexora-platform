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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CleanProductionSeedTest {

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) {
		EmbeddedDatabase.start();
		registry.add("spring.datasource.url", () -> System.getProperty("spring.datasource.url"));
		registry.add("spring.datasource.username", () -> "postgres");
		registry.add("spring.datasource.password", () -> "");
		registry.add("platform.seed.rehearsal", () -> "false");
	}

	@Autowired
	private MockMvc mockMvc;

	@Test
	void aCleanStartHasOnlyTheOperator() throws Exception {
		MockHttpSession operator = login("operator", "operator123");
		mockMvc.perform(get("/api/operator/instances").session(operator))
				.andExpect(status().isOk())
				.andExpect(content().json("[]"));
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"instanceSlug":"abc","username":"admin","password":"admin123"}
								"""))
				.andExpect(status().isUnauthorized());
	}

	private MockHttpSession login(String username, String password) throws Exception {
		return (MockHttpSession) mockMvc.perform(post("/api/operator/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"username":"%s","password":"%s"}
								""".formatted(username, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value(username))
				.andReturn()
				.getRequest()
				.getSession();
	}

}
