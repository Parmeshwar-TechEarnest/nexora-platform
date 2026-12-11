package com.platform;

import com.platform.auth.SignOnProofs;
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

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SignOnProofFlowTest {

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
	void aSignedReturnOpensASessionForTheMatchingPerson() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Proof Harbor", "proof.admin");
		create(operator, "Proof Other", "other.proof");
		String harborId = instanceId(body(getJson(operator, "/api/operator/instances")), "proof_harbor");
		mockMvc.perform(put("/api/operator/instances/" + harborId + "/sso")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"enabled\":true}"))
				.andExpect(status().isOk());

		MockHttpSession admin = login("/api/auth/login", "proof_harbor", "proof.admin", "harbor12345");
		mockMvc.perform(put("/api/sign-on")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"address\":\"https://idp.example/proof\"}"))
				.andExpect(status().isOk());
		MvcResult details = mockMvc.perform(get("/api/sign-on").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.secret").value(not(emptyOrNullString())))
				.andReturn();
		String secret = com.jayway.jsonpath.JsonPath.read(details.getResponse().getContentAsString(), "$.secret");

		mockMvc.perform(get("/api/auth/sign-on").param("instance", "proof_harbor"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(true))
				.andExpect(jsonPath("$.address").value("https://idp.example/proof"))
				.andExpect(jsonPath("$.secret").value(nullValue()));

		long expires = Instant.now().getEpochSecond() + 60;
		String proof = SignOnProofs.sign(secret, "proof_harbor", "proof.admin", expires);
		MvcResult returned = mockMvc.perform(post("/api/auth/sign-on/return")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(expires, proof)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("proof.admin"))
				.andReturn();
		MockHttpSession session = (MockHttpSession) returned.getRequest().getSession(false);
		mockMvc.perform(get("/api/auth/me").session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("proof.admin"));
		mockMvc.perform(post("/api/auth/sign-on/return")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(expires, proof)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("This sign-in proof was already used"));

		String wrong = SignOnProofs.sign(secret, "proof_harbor", "proof.admin", expires + 1);
		mockMvc.perform(post("/api/auth/sign-on/return")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instance\":\"proof_harbor\",\"username\":\"proof.admin\",\"expires\":" + (expires + 1) + ",\"proof\":\"abcd\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("The sign-in proof was not accepted"));
		long past = Instant.now().getEpochSecond() - 30;
		mockMvc.perform(post("/api/auth/sign-on/return")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(past, SignOnProofs.sign(secret, "proof_harbor", "proof.admin", past))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("This sign-in proof has expired"));
		mockMvc.perform(post("/api/auth/sign-on/return")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instance\":\"proof_other\",\"username\":\"other.proof\",\"expires\":" + expires + ",\"proof\":\"" + wrong + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Single sign-on is turned off"));

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"proof_harbor\",\"username\":\"proof.admin\",\"password\":\"harbor12345\"}"))
				.andExpect(status().isOk());
	}

	private String body(long expires, String proof) {
		return "{\"instance\":\"proof_harbor\",\"username\":\"proof.admin\",\"expires\":" + expires + ",\"proof\":\"" + proof + "\"}";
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
