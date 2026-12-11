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

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class StorageLimitFlowTest {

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
	void aCompanyCannotStoreMoreThanItsLimit() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Store Harbor", "store.admin", "[\"HRSD\"]");
		create(operator, "Store Other", "other.store", "[\"HRSD\"]");
		String harborId = instanceId(body(getJson(operator, "/api/operator/instances")), "store_harbor");

		mockMvc.perform(put("/api/operator/instances/" + harborId + "/storage-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"storageLimitMb\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Storage limit must be at least 1"));
		mockMvc.perform(put("/api/operator/instances/" + harborId + "/storage-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"storageLimitMb\":1}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.storageLimitMb").value(1));

		MockHttpSession admin = login("/api/auth/login", "store_harbor", "store.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "store_other", "other.store", "harbor12345");
		String harborRecord = record(admin);
		String otherRecord = record(other);
		MockMultipartFile small = new MockMultipartFile("file", "note.txt", "text/plain", "hello".getBytes());
		MockMultipartFile large = new MockMultipartFile("file", "pack.bin", "application/octet-stream", new byte[1024 * 1024]);

		mockMvc.perform(multipart(harborRecord).file(small).session(admin)).andExpect(status().isOk());
		mockMvc.perform(multipart(harborRecord).file(large).session(admin))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("This company can store 1 MB"));
		mockMvc.perform(multipart(otherRecord).file(large).session(other)).andExpect(status().isOk());

		mockMvc.perform(post("/api/operator/instances/" + harborId + "/uat")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"instanceName":"Store Harbor UAT","adminUsername":"uat.store","adminPassword":"harbor12345","adminDisplayName":"Store Harbor UAT Admin"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.storageLimitMb").value(1));

		mockMvc.perform(put("/api/operator/instances/" + harborId + "/storage-limit")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"storageLimitMb\":null}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.storageLimitMb").value(nullValue()));
		mockMvc.perform(multipart(harborRecord).file(large).session(admin)).andExpect(status().isOk());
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
				.andExpect(jsonPath("$.storageLimitMb").value(nullValue()));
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
