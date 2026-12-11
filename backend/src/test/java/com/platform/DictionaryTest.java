package com.platform;

import com.platform.config.EmbeddedDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DictionaryTest {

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
	void definingATableCreatesRealColumnsAndKeepsRows() throws Exception {
		MockHttpSession admin = login("abc", "admin", "admin123");
		mockMvc.perform(post("/api/tables")
						.session(login("abc", "employee", "employee123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(tableJson("Workspace", "Blocked", null, """
								[{"label":"Name","type":"TEXT","required":true}]
								""")))
				.andExpect(status().isForbidden());

		MvcResult office = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(tableJson("Workspace", "Office", null, """
								[{"label":"Site","type":"TEXT","required":true}]
								""")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.storageName").exists())
				.andReturn();
		String officeId = com.jayway.jsonpath.JsonPath.read(office.getResponse().getContentAsString(), "$.id");
		String officeStorage = com.jayway.jsonpath.JsonPath.read(office.getResponse().getContentAsString(), "$.storageName");

		MvcResult site = mockMvc.perform(post("/api/tables/" + officeId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"site\":\"Harbor\"}}"))
				.andExpect(status().isOk())
				.andReturn();
		String siteId = com.jayway.jsonpath.JsonPath.read(site.getResponse().getContentAsString(), "$.id");

		MvcResult visitor = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content(tableJson("Workspace", "Visitor log", officeId, """
								[
								  {"label":"Visitor name","type":"TEXT","required":true},
								  {"label":"Badge","type":"NUMBER","required":true},
								  {"label":"Visit date","type":"DATE","required":true},
								  {"label":"Arrived at","type":"DATE_TIME","required":true},
								  {"label":"Expected","type":"BOOLEAN","required":true},
								  {"label":"Status","type":"CHOICE","required":true,"choices":["Expected","Arrived"]},
								  {"label":"Home site","type":"REFERENCE","required":true,"referenceTableId":"%s"},
								  {"label":"Comments","type":"JOURNAL","required":false,"journalKind":"COMMENT"},
								  {"label":"Work notes","type":"JOURNAL","required":false,"journalKind":"WORK_NOTE"}
								]
								""".formatted(officeId))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.extendsTableLabel").value("Office"))
				.andExpect(jsonPath("$.fields[0].name").value("site"))
				.andExpect(jsonPath("$.fields[0].inherited").value(true))
				.andReturn();
		String visitorBody = visitor.getResponse().getContentAsString();
		assertEquals(List.of("COMMENT"), com.jayway.jsonpath.JsonPath.read(visitorBody, "$.fields[?(@.name == 'comments')].journalKind"));
		assertEquals(List.of("WORK_NOTE"), com.jayway.jsonpath.JsonPath.read(visitorBody, "$.fields[?(@.name == 'work_notes')].journalKind"));
		assertEquals(List.of("Expected"), com.jayway.jsonpath.JsonPath.read(visitorBody, "$.fields[?(@.name == 'status')].choices[0]"));
		String visitorId = com.jayway.jsonpath.JsonPath.read(visitorBody, "$.id");
		String visitorStorage = com.jayway.jsonpath.JsonPath.read(visitor.getResponse().getContentAsString(), "$.storageName");

		mockMvc.perform(post("/api/tables/" + visitorId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{
								  "site":"Harbor annex",
								  "visitor_name":"Sam",
								  "badge":"14",
								  "visit_date":"2026-11-24",
								  "arrived_at":"2026-11-24T09:30",
								  "expected":"false",
								  "status":"Arrived",
								  "home_site":"%s",
								  "comments":"Host is in the lobby",
								  "work_notes":"Badge printed"
								}}
								""".formatted(siteId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.visitor_name").value("Sam"))
				.andExpect(jsonPath("$.values.badge").value("14"))
				.andExpect(jsonPath("$.values.visit_date").value("2026-11-24"))
				.andExpect(jsonPath("$.values.arrived_at").value("2026-11-24T09:30:00Z"))
				.andExpect(jsonPath("$.values.expected").value("false"))
				.andExpect(jsonPath("$.values.home_site").value(siteId))
				.andExpect(jsonPath("$.values.comments").value("Host is in the lobby"))
				.andExpect(jsonPath("$.values.work_notes").value("Badge printed"))
				.andExpect(jsonPath("$.updateCount").value(1));

		Integer legacy = jdbc.queryForObject(
				"select count(*) from data_record where table_id = ?",
				Integer.class,
				UUID.fromString(visitorId)
		);
		assertEquals(0, legacy);

		List<String> columns = jdbc.queryForList(
				"""
				select column_name from information_schema.columns
				where table_schema = 'public' and table_name = ?
				""",
				String.class,
				visitorStorage
		);
		assertTrue(columns.containsAll(List.of(
				"id", "instance_id", "created_at", "created_by", "updated_at", "updated_by", "update_count", "active", "site", "visitor_name"
		)));
		assertEquals(0, columns.stream().filter(column -> column.equals("comments") || column.equals("work_notes")).count());

		mockMvc.perform(post("/api/tables/" + visitorId + "/fields")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"fields":[{"label":"Badge color","type":"TEXT","required":false}]}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fields[?(@.name == 'badge_color')]").exists());

		mockMvc.perform(get("/api/tables/" + visitorId + "/records").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].values.visitor_name").value("Sam"))
				.andExpect(jsonPath("$[0].values.badge_color").value(""))
				.andExpect(jsonPath("$[0].values.comments").value("Host is in the lobby"));

		List<String> added = jdbc.queryForList(
				"""
				select column_name from information_schema.columns
				where table_schema = 'public' and table_name = ? and column_name = 'badge_color'
				""",
				String.class,
				visitorStorage
		);
		assertEquals(List.of("badge_color"), added);
		assertTrue(jdbc.queryForList(
				"select column_name from information_schema.columns where table_schema = 'public' and table_name = ?",
				String.class,
				officeStorage
		).contains("site"));

		MockHttpSession operator = operator();
		MvcResult second = mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Other Co",
								  "instanceName": "Other Production",
								  "adminUsername": "other.admin",
								  "adminPassword": "other12345",
								  "adminDisplayName": "Other Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String slug = com.jayway.jsonpath.JsonPath.read(second.getResponse().getContentAsString(), "$.slug");
		MockHttpSession other = login(slug, "other.admin", "other12345");
		mockMvc.perform(get("/api/tables/" + visitorId).session(other)).andExpect(status().isNotFound());
		mockMvc.perform(get("/api/tables/" + visitorId + "/records").session(other)).andExpect(status().isNotFound());

		MvcResult foreign = mockMvc.perform(post("/api/tables")
						.session(other)
						.contentType(MediaType.APPLICATION_JSON)
						.content(tableJson("Workspace", "Note", null, """
								[{"label":"Body","type":"TEXT","required":true}]
								""")))
				.andExpect(status().isOk())
				.andReturn();
		String foreignId = com.jayway.jsonpath.JsonPath.read(foreign.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/tables/" + visitorId + "/fields")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"fields":[{"label":"Elsewhere","type":"REFERENCE","required":false,"referenceTableId":"%s"}]}
								""".formatted(foreignId)))
				.andExpect(status().isBadRequest());
	}

	private String tableJson(String application, String label, String extendsTableId, String fields) {
		String parent = extendsTableId == null ? "" : ",\"extendsTableId\":\"" + extendsTableId + "\"";
		return """
				{"applicationName":"%s","label":"%s","groupName":"Employees"%s,"fields":%s}
				""".formatted(application, label, parent, fields);
	}

	private MockHttpSession operator() throws Exception {
		MvcResult result = mockMvc.perform(post("/api/operator/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"operator\",\"password\":\"operator123\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private MockHttpSession login(String instance, String username, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"instanceSlug\":\"" + instance + "\",\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
