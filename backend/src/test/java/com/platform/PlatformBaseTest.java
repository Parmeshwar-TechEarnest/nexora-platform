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
class PlatformBaseTest {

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
	void adminDefinesATableAndSavesARecord() throws Exception {
		MockHttpSession admin = login("admin", "admin123");

		MvcResult created = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "Workspace",
								  "label": "Laptop Allocation",
								  "groupName": "Employees",
								  "fields": [
								    {"label": "Employee", "type": "TEXT", "required": true},
								    {"label": "Status", "type": "CHOICE", "required": true, "choices": ["Requested", "Allocated"]}
								  ]
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.label").value("Laptop Allocation"))
				.andExpect(jsonPath("$.groups[0]").value("Employees"))
				.andExpect(jsonPath("$.fields[0].name").value("employee"))
				.andReturn();

		String tableId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

		MvcResult saved = mockMvc.perform(post("/api/tables/" + tableId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values": {"employee": "Priya", "status": "Requested"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.employee").value("Priya"))
				.andReturn();
		String recordId = com.jayway.jsonpath.JsonPath.read(saved.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(put("/api/tables/" + tableId + "/records/" + recordId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values": {"employee": "Priya", "status": "Allocated"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.status").value("Allocated"));

		MockHttpSession employee = login("employee", "employee123");
		mockMvc.perform(get("/api/tables/" + tableId).session(employee))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.label").value("Laptop Allocation"));

		MockHttpSession outsider = login("outsider", "outsider123");
		mockMvc.perform(get("/api/tables/" + tableId).session(outsider))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/tables").session(outsider))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	private MockHttpSession login(String username, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"abc\",\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
