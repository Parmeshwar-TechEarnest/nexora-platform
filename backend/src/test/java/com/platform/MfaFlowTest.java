package com.platform;

import com.platform.auth.Totp;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MfaFlowTest {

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
	void passwordLoginRequiresAuthenticatorCodeAfterEnrollment() throws Exception {
		MockHttpSession operator = passwordLogin("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Mfa Harbor",
								  "instanceName": "Mfa Harbor",
								  "adminUsername": "mfa.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Mfa Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());

		MockHttpSession admin = passwordLogin("/api/auth/login", "mfa_harbor", "mfa.admin", "harbor12345");
		MvcResult setup = mockMvc.perform(post("/api/auth/mfa/setup").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.secret").isNotEmpty())
				.andExpect(jsonPath("$.otpAuthUri").isNotEmpty())
				.andReturn();
		String secret = com.jayway.jsonpath.JsonPath.read(setup.getResponse().getContentAsString(), "$.secret");

		mockMvc.perform(post("/api/auth/mfa/confirm")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"" + Totp.code(secret) + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(true));

		MvcResult challenged = mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"instanceSlug":"mfa_harbor","username":"mfa.admin","password":"harbor12345"}
								"""))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.mfaRequired").value(true))
				.andReturn();
		MockHttpSession pending = (MockHttpSession) challenged.getRequest().getSession(false);

		mockMvc.perform(post("/api/auth/mfa/verify")
						.session(pending)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"" + Totp.code(secret) + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("mfa.admin"));

		MvcResult again = mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"instanceSlug":"mfa_harbor","username":"mfa.admin","password":"harbor12345"}
								"""))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.mfaRequired").value(true))
				.andReturn();
		MockHttpSession pendingAgain = (MockHttpSession) again.getRequest().getSession(false);
		MvcResult signedIn = mockMvc.perform(post("/api/auth/mfa/verify")
						.session(pendingAgain)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"" + Totp.code(secret) + "\"}"))
				.andExpect(status().isOk())
				.andReturn();
		MockHttpSession session = (MockHttpSession) signedIn.getRequest().getSession(false);

		mockMvc.perform(post("/api/auth/mfa/disable")
						.session(session)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"" + Totp.code(secret) + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(false));

		passwordLogin("/api/auth/login", "mfa_harbor", "mfa.admin", "harbor12345");
	}

	private MockHttpSession passwordLogin(String path, String instanceSlug, String username, String password) throws Exception {
		String body = instanceSlug == null
				? "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)
				: "{\"instanceSlug\":\"%s\",\"username\":\"%s\",\"password\":\"%s\"}".formatted(instanceSlug, username, password);
		MvcResult result = mockMvc.perform(post(path)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
