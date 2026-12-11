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
class ReleaseTrackFlowTest {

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
	void stableInstancesSkipEarlyPackageVersionsUntilTheTrackIsOpened() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/packages")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content(packageBody(false, "STABLE")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.releaseTrack").value("STABLE"));

		MvcResult created = mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Track Harbor",
								  "instanceName": "Track Harbor",
								  "adminUsername": "track.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Track Admin",
								  "products": ["TRACK"]
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.releaseTrack").value("STABLE"))
				.andReturn();
		String instanceId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

		MockHttpSession admin = login("/api/auth/login", "track_harbor", "track.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/TRACK/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.latestVersion").value(1));

		mockMvc.perform(post("/api/operator/packages")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content(packageBody(true, "EARLY")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2))
				.andExpect(jsonPath("$.releaseTrack").value("EARLY"));

		mockMvc.perform(get("/api/applications").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.code == 'TRACK')].latestVersion").value(org.hamcrest.Matchers.contains(1)));
		mockMvc.perform(post("/api/applications/TRACK/upgrade").session(admin))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("This version is already installed"));

		mockMvc.perform(put("/api/operator/instances/" + instanceId + "/release-track")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"releaseTrack\":\"EARLY\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.releaseTrack").value("EARLY"));

		mockMvc.perform(get("/api/applications").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.code == 'TRACK')].latestVersion").value(org.hamcrest.Matchers.contains(2)));
		mockMvc.perform(post("/api/applications/TRACK/upgrade").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));
		mockMvc.perform(get("/api/applications/upgrades").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].applicationCode").value("TRACK"))
				.andExpect(jsonPath("$[0].fromVersion").value(1))
				.andExpect(jsonPath("$[0].toVersion").value(2))
				.andExpect(jsonPath("$[0].releaseTrack").value("EARLY"));
	}

	private String packageBody(boolean badge, String track) {
		String fields = badge
				? """
				[{"label":"Visitor","type":"TEXT","required":true},{"label":"Badge","type":"TEXT","required":false}]
				"""
				: """
				[{"label":"Visitor","type":"TEXT","required":true}]
				""";
		return """
				{
				  "code": "TRACK",
				  "name": "Track desk",
				  "description": "Visitor records for release tracks.",
				  "releaseTrack": "%s",
				  "roles": [{"code": "RECEPTIONIST", "name": "Receptionist"}],
				  "tables": [{
				    "label": "Visitor log",
				    "extendsTask": true,
				    "numberPrefix": "TRK",
				    "groupName": "Front desk",
				    "fields": %s,
				    "form": [{"name": "Details", "fields": ["Number", "Visitor", "Short description"]}],
				    "list": {"columns": ["Number", "Visitor", "Short description"], "sortField": "Number", "sortDirection": "DESC"},
				    "access": [{"operation":"READ","decision":"ALLOW","subjectKind":"ROLE","roleName":"RECEPTIONIST"}]
				  }],
				  "catalogItems": [{"name":"Expect a visitor","detail":"Front desk"}],
				  "flows": [{"name":"Notify the host","detail":"Tell the host"}],
				  "notifications": [{"name":"Host notified","detail":"Tell the host"}],
				  "slas": [{"name":"Same day","detail":"Same day","durationMinutes":480,"schedule":"8x5"}]
				}
				""".formatted(track, fields);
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
