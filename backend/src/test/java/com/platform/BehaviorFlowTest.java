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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BehaviorFlowTest {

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
	void aPackageRunsRulesFlowsApprovalsNotificationsAndSlas() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/packages")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content(packageBody()))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Rhythm Harbor",
								  "instanceName": "Rhythm Harbor Production",
								  "adminUsername": "rhythm.admin",
								  "adminPassword": "rhythm12345",
								  "adminDisplayName": "Rhythm Admin",
								  "products": ["RHYTHM"]
								}
								"""))
				.andExpect(status().isOk());

		MockHttpSession admin = login("/api/auth/login", "rhythm_harbor_production", "rhythm.admin", "rhythm12345");
		mockMvc.perform(post("/api/applications/RHYTHM/install").session(admin)).andExpect(status().isOk());
		String hostId = com.jayway.jsonpath.JsonPath.read(mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(person("Rhythm Host", "host@rhythm.test", "rhythm.host")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(person("Rhythm Employee", "employee@rhythm.test", "rhythm.employee")))
				.andExpect(status().isOk());
		assign(admin, "Employees", "rhythm.employee");

		String tables = getJson(admin, "/api/tables");
		String visit = tableId(tables, "Visit");
		String followUp = tableId(tables, "Follow up");
		String scratch = tableId(tables, "Scratch");

		mockMvc.perform(post("/api/tables/" + visit + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(visitBody(hostId, "no")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("This note is refused"));

		MvcResult created = mockMvc.perform(post("/api/tables/" + visit + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(visitBody(hostId, "ok")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.badge").value("Needed"))
				.andReturn();
		String visitId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

		String started = getJson(admin, "/api/tables/" + visit + "/records/" + visitId + "/slas");
		assertNotNull(first(com.jayway.jsonpath.JsonPath.read(started, "$[?(@.name == 'Fast clock')].breachedAt")));
		assertNull(first(com.jayway.jsonpath.JsonPath.read(started, "$[?(@.name == 'Open clock')].pausedAt")));
		assertNull(first(com.jayway.jsonpath.JsonPath.read(started, "$[?(@.name == 'Open clock')].breachedAt")));

		MockHttpSession employee = login("/api/auth/login", "rhythm_harbor_production", "rhythm.employee", "person12345");
		mockMvc.perform(post("/api/tables/" + scratch + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"note":"A slip"}}
								"""))
				.andExpect(status().isForbidden());
		assertEquals(0, ((List<?>) com.jayway.jsonpath.JsonPath.read(getJson(employee, "/api/tables/" + scratch + "/records"), "$")).size());

		mockMvc.perform(post("/api/tables/" + scratch + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"note":"A slip"}}
								"""))
				.andExpect(status().isOk());

		MockHttpSession host = login("/api/auth/login", "rhythm_harbor_production", "rhythm.host", "person12345");
		MvcResult approval = mockMvc.perform(get("/api/approvals").session(host))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].username").value("rhythm.host"))
				.andExpect(jsonPath("$[0].decision").value("PENDING"))
				.andExpect(jsonPath("$[0].flowName").value("Ask the host"))
				.andExpect(jsonPath("$[0].decidedAt").value(nullValue()))
				.andExpect(jsonPath("$[0].askedAt").isNotEmpty())
				.andReturn();
		String approvalId = com.jayway.jsonpath.JsonPath.read(approval.getResponse().getContentAsString(), "$[0].id");
		mockMvc.perform(post("/api/approvals/" + approvalId + "/decide")
						.session(host)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"decision":"APPROVED"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.decision").value("APPROVED"))
				.andExpect(jsonPath("$.decidedAt").isNotEmpty());

		List<String> work = com.jayway.jsonpath.JsonPath.read(getJson(admin, "/api/tables/" + followUp + "/records"), "$[*].values.short_description");
		assertEquals(List.of("Copy the note", "Prepare a badge"), work.stream().sorted().toList());

		mockMvc.perform(get("/api/notifications").session(host))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].subject").value("Expect Ada"))
				.andExpect(jsonPath("$[0].body").value("Ada is coming"))
				.andExpect(jsonPath("$[0].emailedAt").value(nullValue()));

		mockMvc.perform(put("/api/tables/" + visit + "/records/" + visitId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(visitBody(hostId, "ok").replace("\"hold\":\"\"", "\"hold\":\"yes\"")))
				.andExpect(status().isOk());
		String paused = getJson(admin, "/api/tables/" + visit + "/records/" + visitId + "/slas");
		assertNotNull(first(com.jayway.jsonpath.JsonPath.read(paused, "$[?(@.name == 'Open clock')].pausedAt")));
		assertNull(first(com.jayway.jsonpath.JsonPath.read(paused, "$[?(@.name == 'Open clock')].breachedAt")));
	}

	private String visitBody(String hostId, String note) {
		return """
				{"values":{"short_description":"Ada visit","state":"Open","visitor_name":"Ada","note":"%s","opened_for":"%s","hold":""}}
				""".formatted(note, hostId);
	}

	private String packageBody() {
		return """
				{
				  "code": "RHYTHM",
				  "name": "Rhythm",
				  "description": "Rules, flows, and clocks",
				  "tables": [
				    {
				      "label": "Visit",
				      "extendsTask": true,
				      "numberPrefix": "VST",
				      "groupName": "Employees",
				      "fields": [
				        {"label": "Visitor name", "type": "TEXT", "required": true},
				        {"label": "Note", "type": "TEXT", "required": false},
				        {"label": "Badge", "type": "TEXT", "required": false},
				        {"label": "Hold", "type": "TEXT", "required": false}
				      ],
				      "form": [{"name": "Details", "fields": ["Visitor name", "Note", "Badge", "Hold"]}],
				      "list": {"columns": ["Visitor name"], "sortField": "Visitor name", "sortDirection": "ASC"},
				      "access": []
				    },
				    {
				      "label": "Follow up",
				      "extendsTask": true,
				      "numberPrefix": "FUP",
				      "groupName": "Front desk",
				      "fields": [{"label": "Note", "type": "TEXT", "required": false}],
				      "form": [{"name": "Details", "fields": ["Note"]}],
				      "list": {"columns": ["Note"], "sortField": "Note", "sortDirection": "ASC"},
				      "access": []
				    },
				    {
				      "label": "Scratch",
				      "extendsTask": false,
				      "groupName": "Employees",
				      "fields": [{"label": "Note", "type": "TEXT", "required": false}],
				      "form": [{"name": "Details", "fields": ["Note"]}],
				      "list": {"columns": ["Note"], "sortField": "Note", "sortDirection": "ASC"},
				      "access": []
				    }
				  ],
				  "businessRules": [
				    {
				      "name": "Block a refused note",
				      "table": "Visit",
				      "conditionField": "Note",
				      "conditionValue": "no",
				      "rejectMessage": "This note is refused"
				    },
				    {
				      "name": "Stamp the badge",
				      "table": "Visit",
				      "setField": "Badge",
				      "setValue": "Needed"
				    }
				  ],
				  "notifications": [
				    {
				      "name": "Host notified",
				      "detail": "Tell the host",
				      "subject": "Expect {Visitor name}",
				      "body": "{Visitor name} is coming"
				    }
				  ],
				  "flows": [
				    {
				      "name": "Ask the host",
				      "detail": "Wait, then prepare a badge and tell the host",
				      "table": "Visit",
				      "when": "AFTER_INSERT",
				      "steps": [
				        {"action": "APPROVAL", "approverField": "Opened for"},
				        {"action": "TASK", "taskTable": "Follow up", "shortDescription": "Prepare a badge", "assignmentGroup": "Front desk"},
				        {"action": "NOTIFY", "notification": "Host notified", "recipientField": "Opened for"}
				      ]
				    },
				    {
				      "name": "Copy a scratch",
				      "detail": "Create the follow-up immediately",
				      "table": "Scratch",
				      "when": "AFTER_INSERT",
				      "steps": [
				        {"action": "TASK", "taskTable": "Follow up", "shortDescription": "Copy the note", "assignmentGroup": "Front desk"}
				      ]
				    }
				  ],
				  "slas": [
				    {
				      "name": "Fast clock",
				      "detail": "A badge request is already due",
				      "table": "Visit",
				      "startField": "Badge",
				      "startValue": "Needed",
				      "durationMinutes": 0,
				      "schedule": "CLOCK"
				    },
				    {
				      "name": "Open clock",
				      "detail": "Pause while the visit is on hold",
				      "table": "Visit",
				      "startField": "State",
				      "startValue": "Open",
				      "pauseField": "Hold",
				      "pauseValue": "yes",
				      "durationMinutes": 60,
				      "schedule": "CLOCK"
				    }
				  ]
				}
				""";
	}

	private void assign(MockHttpSession admin, String groupName, String username) throws Exception {
		String groups = getJson(admin, "/api/directory/groups");
		String groupId = first(com.jayway.jsonpath.JsonPath.read(groups, "$[?(@.name == '" + groupName + "')].id"));
		mockMvc.perform(put("/api/directory/groups/" + groupId)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"" + username + "\"],\"roles\":[]}"))
				.andExpect(status().isOk());
	}

	private String person(String name, String email, String username) {
		return """
				{"displayName":"%s","email":"%s","username":"%s","password":"person12345","active":true,"roles":["EMPLOYEE"]}
				""".formatted(name, email, username);
	}

	private String tableId(String json, String label) {
		return first(com.jayway.jsonpath.JsonPath.read(json, "$[?(@.label == '" + label + "')].id"));
	}

	private <T> T first(List<T> values) {
		return values.get(0);
	}

	private String getJson(MockHttpSession session, String path) throws Exception {
		return mockMvc.perform(get(path).session(session))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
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
