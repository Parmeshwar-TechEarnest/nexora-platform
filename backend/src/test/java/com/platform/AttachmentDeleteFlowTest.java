package com.platform;

import com.platform.config.EmbeddedDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AttachmentDeleteFlowTest {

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
	void removingAFileFreesTheCompanyStorage() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Delete Harbor", "delete.admin");
		create(operator, "Delete Other", "other.delete");
		String harborId = instanceId(body(getJson(operator, "/api/operator/instances")), "delete_harbor");
		mockMvc.perform(put("/api/operator/instances/" + harborId + "/storage-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"storageLimitMb\":1}"))
				.andExpect(status().isOk());

		MockHttpSession admin = login("/api/auth/login", "delete_harbor", "delete.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "delete_other", "other.delete", "harbor12345");
		String path = record(admin);
		String otherPath = record(other);
		MockMultipartFile first = new MockMultipartFile("file", "first.bin", "application/octet-stream", new byte[600 * 1024]);
		MockMultipartFile second = new MockMultipartFile("file", "second.bin", "application/octet-stream", new byte[600 * 1024]);

		MvcResult uploaded = mockMvc.perform(multipart(path).file(first).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fileName").value("first.bin"))
				.andReturn();
		String attachmentId = com.jayway.jsonpath.JsonPath.read(uploaded.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(multipart(path).file(second).session(admin))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("This company can store 1 MB"));

		mockMvc.perform(delete(path + "/" + attachmentId).session(other))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete(path + "/" + attachmentId).session(admin))
				.andExpect(status().isNoContent())
				.andExpect(content().string(""));
		mockMvc.perform(get(path).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get(path + "/" + attachmentId).session(admin))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("File not found"));
		mockMvc.perform(multipart(path).file(second).session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fileName").value("second.bin"));
		mockMvc.perform(delete(otherPath + "/" + attachmentId).session(other))
				.andExpect(status().isNotFound());
	}

	private String record(MockHttpSession admin) throws Exception {
		MvcResult table = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "Files",
								  "label": "Folder",
								  "groupName": "Keepers",
								  "fields": [{"label": "Title", "type": "TEXT", "required": true}]
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String tableId = com.jayway.jsonpath.JsonPath.read(table.getResponse().getContentAsString(), "$.id");
		MvcResult saved = mockMvc.perform(post("/api/tables/" + tableId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"title\":\"One\"}}"))
				.andExpect(status().isOk())
				.andReturn();
		String recordId = com.jayway.jsonpath.JsonPath.read(saved.getResponse().getContentAsString(), "$.id");
		return "/api/tables/" + tableId + "/records/" + recordId + "/attachments";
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

	private String getJson(MockHttpSession session, String path) throws Exception {
		return mockMvc.perform(get(path).session(session))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
	}

	private String instanceId(String json, String slug) {
		List<?> matches = com.jayway.jsonpath.JsonPath.read(json, "$[?(@.slug == '" + slug + "')].id");
		return matches.get(0).toString();
	}

	private String body(String json) {
		return json;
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
