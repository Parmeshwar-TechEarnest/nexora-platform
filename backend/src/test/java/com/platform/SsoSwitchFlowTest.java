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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SsoSwitchFlowTest {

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
	void theIdentityProviderAddressOpensOnlyWhenSingleSignOnIsOn() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Sign Harbor", "sign.admin");
		create(operator, "Sign Other", "other.sign");
		String harborId = instanceId(body(getJson(operator, "/api/operator/instances")), "sign_harbor");

		mockMvc.perform(put("/api/operator/instances/" + harborId + "/sso")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"enabled\":null}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Choose whether single sign-on is on"));
		mockMvc.perform(put("/api/operator/instances/" + harborId + "/sso")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"enabled\":true}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ssoEnabled").value(true));

		MockHttpSession admin = login("/api/auth/login", "sign_harbor", "sign.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "sign_other", "other.sign", "harbor12345");
		mockMvc.perform(get("/api/sign-on").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(true))
				.andExpect(jsonPath("$.address").value(nullValue()));
		mockMvc.perform(put("/api/sign-on")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"address\":\"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Enter the identity provider address"));
		mockMvc.perform(put("/api/sign-on")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"address\":\"https://idp.example/harbor\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.address").value("https://idp.example/harbor"));
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"sign_harbor\",\"username\":\"sign.admin\",\"password\":\"harbor12345\"}"))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/auth/sign-on").param("instance", "sign_harbor"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(true))
				.andExpect(jsonPath("$.address").value("https://idp.example/harbor"));
		mockMvc.perform(get("/api/auth/sign-on").param("instance", "sign_other"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(false))
				.andExpect(jsonPath("$.address").value(nullValue()));
		mockMvc.perform(get("/api/auth/sign-on").param("instance", "missing"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Instance not found"));

		mockMvc.perform(get("/api/sign-on").session(other))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(false));
		mockMvc.perform(put("/api/sign-on")
						.session(other)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"address\":\"https://idp.example/other\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Single sign-on is turned off"));

		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"Sign Employee","email":"employee@sign.test","username":"sign.employee","password":"person12345","active":true,"roles":["EMPLOYEE"]}
								"""))
				.andExpect(status().isOk());
		MockHttpSession employee = login("/api/auth/login", "sign_harbor", "sign.employee", "person12345");
		mockMvc.perform(get("/api/sign-on").session(employee))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("Only an admin can change sign-on"));

		mockMvc.perform(post("/api/operator/instances/" + harborId + "/uat")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"instanceName":"Sign Harbor UAT","adminUsername":"uat.sign","adminPassword":"harbor12345","adminDisplayName":"Sign Harbor UAT Admin"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ssoEnabled").value(true));
		MockHttpSession uat = login("/api/auth/login", "sign_harbor_uat", "uat.sign", "harbor12345");
		mockMvc.perform(get("/api/sign-on").session(uat))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(true))
				.andExpect(jsonPath("$.address").value(nullValue()));

		mockMvc.perform(put("/api/operator/instances/" + harborId + "/sso")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"enabled\":false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ssoEnabled").value(false));
		mockMvc.perform(get("/api/sign-on").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(false))
				.andExpect(jsonPath("$.address").value(nullValue()));
		mockMvc.perform(get("/api/auth/sign-on").param("instance", "sign_harbor"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(false))
				.andExpect(jsonPath("$.address").value(nullValue()));
		mockMvc.perform(put("/api/sign-on")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"address\":\"https://idp.example/harbor\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Single sign-on is turned off"));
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
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ssoEnabled").value(false));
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
