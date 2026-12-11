package com.platform;

import com.platform.config.EmbeddedDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TaskFlowTest {

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) {
		EmbeddedDatabase.start();
		registry.add("spring.datasource.url", () -> System.getProperty("spring.datasource.url"));
		registry.add("spring.datasource.username", () -> "postgres");
		registry.add("spring.datasource.password", () -> "");
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void twoApplicationsExtendTaskWithTheirOwnNumbersNotesFilesAndHistory() throws Exception {
		MockHttpSession admin = login("abc", "admin", "admin123");
		MockHttpSession employee = login("abc", "employee", "employee123");
		String taskId = id(mockMvc.perform(get("/api/tables").session(admin)).andExpect(status().isOk()).andReturn(), "$[?(@.label == 'Task')].id");
		String adminId = id(mockMvc.perform(get("/api/directory/assignees").session(admin)).andReturn(), "$[?(@.username == 'admin')].id");
		String employeeId = id(mockMvc.perform(get("/api/directory/assignees").session(admin)).andReturn(), "$[?(@.username == 'employee')].id");
		MvcResult group = mockMvc.perform(post("/api/directory/groups")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Gate desk\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String groupId = com.jayway.jsonpath.JsonPath.read(group.getResponse().getContentAsString(), "$.id");

		String visitorId = createChild(admin, taskId, "Lobby", "Visitor request", "VST", "Visitor");
		String badgeId = createChild(admin, taskId, "Gate", "Badge request", "BDG", "Badge");
		String visitorStorage = storage(admin, visitorId);
		String badgeStorage = storage(admin, badgeId);
		List<String> visitorColumns = columns(visitorStorage);
		List<String> badgeColumns = columns(badgeStorage);
		assertTrue(visitorColumns.contains("number"));
		assertTrue(visitorColumns.contains("visitor"));
		assertFalse(visitorColumns.contains("badge"));
		assertTrue(badgeColumns.contains("number"));
		assertTrue(badgeColumns.contains("badge"));
		assertFalse(badgeColumns.contains("visitor"));

		MvcResult first = save(admin, visitorId, """
				{
				  "values": {
				    "state": "Open",
				    "priority": "High",
				    "assignment_group": "%s",
				    "assigned_to": "%s",
				    "short_description": "Front desk",
				    "description": "A guest is waiting",
				    "opened_for": "%s",
				    "comments": "Please come in",
				    "work_notes": "Checked the badge",
				    "visitor": "Sam"
				  }
				}
				""".formatted(groupId, adminId, employeeId));
		String firstId = com.jayway.jsonpath.JsonPath.read(first.getResponse().getContentAsString(), "$.id");
		first = mockMvc.perform(get("/api/tables/" + visitorId + "/records").session(admin))
				.andExpect(jsonPath("$[?(@.id == '" + firstId + "')].values.number").exists())
				.andReturn();

		mockMvc.perform(post("/api/tables/" + visitorId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "values": {
								    "state": "In progress",
								    "priority": "Moderate",
								    "short_description": "Follow up",
								    "description": "Second guest",
								    "parent": "%s",
								    "visitor": "Alex"
								  }
								}
								""".formatted(firstId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("VST0001002"))
				.andExpect(jsonPath("$.values.parent").value(firstId))
				.andExpect(jsonPath("$.values.state").value("In progress"));

		String listed = first.getResponse().getContentAsString();
		assertEquals(List.of("VST0001001"), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.number"));
		assertEquals(List.of("Open"), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.state"));
		assertEquals(List.of("High"), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.priority"));
		assertEquals(List.of(groupId), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.assignment_group"));
		assertEquals(List.of(adminId), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.assigned_to"));
		assertEquals(List.of("Front desk"), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.short_description"));
		assertEquals(List.of("A guest is waiting"), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.description"));
		assertEquals(List.of(employeeId), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.opened_for"));
		assertEquals(List.of(adminId), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.opened_by"));
		assertEquals(List.of("Please come in"), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.comments"));
		assertEquals(List.of("Checked the badge"), com.jayway.jsonpath.JsonPath.read(listed, "$[?(@.id == '" + firstId + "')].values.work_notes"));

		mockMvc.perform(post("/api/tables/" + badgeId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"New badge","badge":"Blue"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("BDG0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"));

		String employeeView = mockMvc.perform(get("/api/tables/" + visitorId + "/records").session(employee))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		assertEquals(List.of(false), com.jayway.jsonpath.JsonPath.read(employeeView, "$[?(@.id == '" + firstId + "')].workNotesVisible"));
		assertEquals(List.of("Please come in"), com.jayway.jsonpath.JsonPath.read(employeeView, "$[?(@.id == '" + firstId + "')].values.comments"));
		assertEquals(List.of(), com.jayway.jsonpath.JsonPath.read(employeeView, "$[?(@.id == '" + firstId + "')].values.work_notes"));

		mockMvc.perform(put("/api/tables/" + visitorId + "/records/" + firstId)
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"work_notes\":\"I should not see this\"}}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/tables/" + visitorId + "/records/" + firstId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "values": {
								    "state": "Open",
								    "priority": "High",
								    "assignment_group": "%s",
								    "assigned_to": "%s",
								    "short_description": "Updated desk",
								    "description": "A guest is waiting",
								    "opened_for": "%s",
								    "visitor": "Sam"
								  }
								}
								""".formatted(groupId, adminId, employeeId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.short_description").value("Updated desk"))
				.andExpect(jsonPath("$.values.number").value("VST0001001"));

		String history = mockMvc.perform(get("/api/tables/" + visitorId + "/records/" + firstId + "/history").session(admin))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		assertEquals(List.of("Front desk"), com.jayway.jsonpath.JsonPath.read(history, "$[?(@.fieldName == 'short_description' && @.newValue == 'Updated desk')].oldValue"));
		assertEquals(List.of("Updated desk"), com.jayway.jsonpath.JsonPath.read(history, "$[?(@.fieldName == 'short_description' && @.newValue == 'Updated desk')].newValue"));

		String hidden = mockMvc.perform(get("/api/tables/" + visitorId + "/records/" + firstId + "/history").session(employee))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		assertEquals(List.of(), com.jayway.jsonpath.JsonPath.read(hidden, "$[?(@.fieldName == 'work_notes')]"));

		MvcResult uploaded = mockMvc.perform(multipart("/api/tables/" + visitorId + "/records/" + firstId + "/attachments")
						.file(new MockMultipartFile("file", "note.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8)))
						.session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fileName").value("note.txt"))
				.andReturn();
		String attachmentId = com.jayway.jsonpath.JsonPath.read(uploaded.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/tables/" + visitorId + "/records/" + firstId + "/attachments/" + attachmentId).session(employee))
				.andExpect(status().isOk())
				.andExpect(content().bytes("hello".getBytes(StandardCharsets.UTF_8)));

		MockHttpSession operator = loginOperator();
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Quay",
								  "instanceName": "Quay Production",
								  "adminUsername": "quay.admin",
								  "adminPassword": "quay12345",
								  "adminDisplayName": "Quay Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());
		MockHttpSession quay = login("quay_production", "quay.admin", "quay12345");
		mockMvc.perform(get("/api/tables/" + visitorId + "/records").session(quay)).andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables/" + visitorId + "/records/" + firstId + "/attachments/" + attachmentId).session(quay))
				.andExpect(status().isNotFound());
	}

	private String createChild(MockHttpSession session, String taskId, String application, String label, String prefix, String extra) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/tables")
						.session(session)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "%s",
								  "label": "%s",
								  "groupName": "Employees",
								  "extendsTableId": "%s",
								  "numberPrefix": "%s",
								  "fields": [{"label": "%s", "type": "TEXT", "required": true}]
								}
								""".formatted(application, label, taskId, prefix, extra)))
				.andExpect(status().isOk())
				.andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private MvcResult save(MockHttpSession session, String tableId, String body) throws Exception {
		return mockMvc.perform(post("/api/tables/" + tableId + "/records")
						.session(session)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("VST0001001"))
				.andReturn();
	}

	private String storage(MockHttpSession session, String tableId) throws Exception {
		MvcResult result = mockMvc.perform(get("/api/tables/" + tableId).session(session)).andExpect(status().isOk()).andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.storageName");
	}

	private List<String> columns(String storageName) {
		return jdbc.queryForList(
				"SELECT column_name FROM information_schema.columns WHERE table_schema = 'public' AND table_name = ?",
				String.class,
				storageName
		);
	}

	private String id(MvcResult result, String path) throws Exception {
		List<String> ids = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), path);
		assertFalse(ids.isEmpty());
		return ids.get(0);
	}

	private MockHttpSession login(String instance, String username, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"" + instance + "\",\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private MockHttpSession loginOperator() throws Exception {
		MvcResult result = mockMvc.perform(post("/api/operator/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"operator\",\"password\":\"operator123\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
