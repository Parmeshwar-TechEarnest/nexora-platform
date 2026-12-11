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
class LayoutTest {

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
	void adminArrangesTheFormListAndRelatedRecords() throws Exception {
		MockHttpSession admin = login("abc", "admin", "admin123");
		String officeId = createTable(admin, "Desk", null, """
				[{"label":"Site","type":"TEXT","required":true}]
				""");
		String harborId = record(admin, officeId, "{\"values\":{\"site\":\"Harbor\"}}");
		String pierId = record(admin, officeId, "{\"values\":{\"site\":\"Pier\"}}");
		String visitId = createTable(admin, "Appointment", officeId, """
				[
				  {"label":"Visitor name","type":"TEXT","required":true},
				  {"label":"Status","type":"CHOICE","required":true,"choices":["Expected","Arrived"]},
				  {"label":"Home site","type":"REFERENCE","required":true,"referenceTableId":"%s"}
				]
				""".formatted(officeId));

		mockMvc.perform(get("/api/tables/" + visitId + "/form").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sections[0].name").value("Details"))
				.andExpect(jsonPath("$.sections[0].fields[1]").value("visitor_name"));

		mockMvc.perform(put("/api/tables/" + visitId + "/form")
						.session(login("abc", "employee", "employee123"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"sections":[{"name":"Who","fields":["visitor_name"]}]}
								"""))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/tables/" + visitId + "/form")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"sections":[
								  {"name":"Who","fields":["visitor_name","home_site"]},
								  {"name":"Progress","fields":["status"]}
								]}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sections[0].name").value("Who"))
				.andExpect(jsonPath("$.sections[0].fields[0]").value("visitor_name"))
				.andExpect(jsonPath("$.sections[1].name").value("Progress"))
				.andExpect(jsonPath("$.sections[1].fields[0]").value("status"));

		mockMvc.perform(put("/api/tables/" + visitId + "/list")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"columns":["visitor_name","status"],"sortField":"visitor_name","sortDirection":"DESC","filterField":"","filterValue":""}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.columns[0]").value("visitor_name"))
				.andExpect(jsonPath("$.sortDirection").value("DESC"));

		record(admin, visitId, """
				{"values":{"site":"Harbor","visitor_name":"Alex","status":"Expected","home_site":"%s"}}
				""".formatted(harborId));
		record(admin, visitId, """
				{"values":{"site":"Harbor","visitor_name":"Sam","status":"Arrived","home_site":"%s"}}
				""".formatted(harborId));

		mockMvc.perform(get("/api/tables/" + visitId + "/records").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].values.visitor_name").value("Sam"))
				.andExpect(jsonPath("$[1].values.visitor_name").value("Alex"));

		mockMvc.perform(put("/api/tables/" + visitId + "/list")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"columns":["visitor_name","status"],"sortField":"status","sortDirection":"ASC","filterField":"status","filterValue":"Arrived"}
								"""))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/tables/" + visitId + "/records").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].values.visitor_name").value("Sam"));

		mockMvc.perform(post("/api/tables/" + visitId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"site":"Harbor","visitor_name":"","status":"Arrived","home_site":"%s"}}
								""".formatted(harborId)))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/api/tables/" + visitId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"site":"Harbor","visitor_name":"Pat","status":"Later","home_site":"%s"}}
								""".formatted(harborId)))
				.andExpect(status().isBadRequest());

		mockMvc.perform(put("/api/tables/" + officeId + "/related-lists")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"lists":[{"label":"Visits","relatedTableId":"%s","referenceField":"home_site"}]}
								""".formatted(visitId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].label").value("Visits"))
				.andExpect(jsonPath("$[0].referenceField").value("home_site"));

		mockMvc.perform(get("/api/tables/" + officeId + "/records/" + harborId + "/related").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].label").value("Visits"))
				.andExpect(jsonPath("$[0].records.length()").value(2));
		mockMvc.perform(get("/api/tables/" + officeId + "/records/" + pierId + "/related").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].records.length()").value(0));

		mockMvc.perform(get("/api/tables/" + visitId + "/form").session(login("abc", "outsider", "outsider123")))
				.andExpect(status().isForbidden());
	}

	private String createTable(MockHttpSession session, String label, String extendsTableId, String fields) throws Exception {
		String parent = extendsTableId == null ? "" : ",\"extendsTableId\":\"" + extendsTableId + "\"";
		MvcResult result = mockMvc.perform(post("/api/tables")
						.session(session)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"applicationName":"Workspace","label":"%s","groupName":"Employees"%s,"fields":%s}
								""".formatted(label, parent, fields)))
				.andExpect(status().isOk())
				.andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private String record(MockHttpSession session, String tableId, String body) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/tables/" + tableId + "/records")
						.session(session)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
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
