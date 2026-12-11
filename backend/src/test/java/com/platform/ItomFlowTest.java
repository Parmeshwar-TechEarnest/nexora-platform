package com.platform;

import com.platform.applications.PackageInstaller;
import com.platform.auth.PlatformPrincipal;
import com.platform.config.EmbeddedDatabase;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.InstalledApplication;
import com.platform.domain.InstalledApplicationRepository;
import com.platform.domain.PackageVersionRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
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

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ItomFlowTest {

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
	private PlatformTransactionManager transactionManager;

	@Autowired
	private CustomerInstanceRepository instanceRepository;

	@Autowired
	private PlatformUserRepository userRepository;

	@Autowired
	private PackageVersionRepository versionRepository;

	@Autowired
	private PackageInstaller packageInstaller;

	@Autowired
	private InstalledApplicationRepository installedRepository;

	@Test
	void theServiceDeskRecordsAnOperationalEvent() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Event Harbor", "event.admin", "[\"ITOM\"]");
		create(operator, "Plain Event", "plain.event", "[\"HRSD\"]");

		MockHttpSession blocked = login("/api/auth/login", "plain_event", "plain.event", "harbor12345");
		mockMvc.perform(post("/api/applications/ITOM/install").session(blocked))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("IT Operations Management is not included in the subscription"));

		MockHttpSession admin = login("/api/auth/login", "event_harbor", "event.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/ITOM/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));

		String eventTable = tableId(body(getJson(admin, "/api/tables")), "Operational event");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Event Agent", "agent@event.test", "event.agent", "IT_AGENT");
		person(admin, "Event Employee", "employee@event.test", "event.employee", "EMPLOYEE");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"event.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());

		MockHttpSession agent = login("/api/auth/login", "event_harbor", "event.agent", "person12345");
		MockHttpSession employee = login("/api/auth/login", "event_harbor", "event.employee", "person12345");
		mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The fan is loud"}}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Equipment is required"));
		MvcResult opened = mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The fan is loud","equipment":"Lobby laptop"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("EVT0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.short_description").value("The fan is loud"))
				.andExpect(jsonPath("$.values.equipment").value("Lobby laptop"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andReturn();
		String eventId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/tables/" + eventTable + "/records/" + eventId).session(employee))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The screen is dark","equipment":"Front desk printer"}}
								"""))
				.andExpect(status().isForbidden());
	}

	@Test
	void theEventLinksToTheConfigurationItem() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Signal Harbor", "signal.admin", "[\"CMDB\",\"ITOM\"]");
		MockHttpSession admin = login("/api/auth/login", "signal_harbor", "signal.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/CMDB/install").session(admin)).andExpect(status().isOk());
		mockMvc.perform(post("/api/applications/ITOM/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));

		String tables = body(getJson(admin, "/api/tables"));
		String itemTable = tableId(tables, "Configuration item");
		String eventTable = tableId(tables, "Operational event");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Signal Agent", "agent@signal.test", "signal.agent", "IT_AGENT");
		person(admin, "Signal Employee", "employee@signal.test", "signal.employee", "EMPLOYEE");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"signal.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());
		MockHttpSession agent = login("/api/auth/login", "signal_harbor", "signal.agent", "person12345");
		MockHttpSession employee = login("/api/auth/login", "signal_harbor", "signal.employee", "person12345");
		MvcResult item = mockMvc.perform(post("/api/tables/" + itemTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Lobby laptop","serial_number":"SN-100","model":"Notebook"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("CI0001001"))
				.andReturn();
		String itemId = com.jayway.jsonpath.JsonPath.read(item.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The fan is loud","configuration_item":"%s"}}
								""".formatted(itemId)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Equipment is required"));
		MvcResult opened = mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The fan is loud","equipment":"Lobby laptop","configuration_item":"%s"}}
								""".formatted(itemId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("EVT0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.equipment").value("Lobby laptop"))
				.andExpect(jsonPath("$.values.configuration_item").value(itemId))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andReturn();
		String eventId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(put("/api/tables/" + eventTable + "/records/" + eventId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The fan is loud","state":"Open","equipment":"Lobby laptop","configuration_item":"00000000-0000-0000-0000-000000000000"}}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Configuration item must refer to a record in this instance"));
		mockMvc.perform(get("/api/tables/" + eventTable + "/records/" + eventId).session(employee))
				.andExpect(status().isForbidden());
	}

	@Test
	void theLinkAppearsAfterTheConfigurationItemIsInstalled() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Late Gear", "late.admin", "[\"CMDB\",\"ITOM\"]");
		MockHttpSession admin = login("/api/auth/login", "late_gear", "late.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/ITOM/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));
		String eventTable = tableId(body(getJson(admin, "/api/tables")), "Operational event");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Late Agent", "agent@late.test", "late.agent", "IT_AGENT");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"late.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());
		MockHttpSession agent = login("/api/auth/login", "late_gear", "late.agent", "person12345");
		MvcResult opened = mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The fan is loud","equipment":"Lobby laptop"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("EVT0001001"))
				.andReturn();
		String eventId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(post("/api/applications/CMDB/install").session(admin)).andExpect(status().isOk());
		String itemTable = tableId(body(getJson(admin, "/api/tables")), "Configuration item");
		MvcResult item = mockMvc.perform(post("/api/tables/" + itemTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Lobby laptop"}}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String itemId = com.jayway.jsonpath.JsonPath.read(item.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(put("/api/tables/" + eventTable + "/records/" + eventId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The fan is loud","state":"Open","equipment":"Lobby laptop","configuration_item":"%s"}}
								""".formatted(itemId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("EVT0001001"))
				.andExpect(jsonPath("$.values.equipment").value("Lobby laptop"))
				.andExpect(jsonPath("$.values.configuration_item").value(itemId));
	}

	@Test
	void anUpgradeKeepsTheEventAndAddsTheLink() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Upgrade Event", "upgrade.event", "[\"CMDB\",\"ITOM\"]");
		installVersion(1, "upgrade_event", "upgrade.event");
		MockHttpSession admin = login("/api/auth/login", "upgrade_event", "upgrade.event", "harbor12345");
		mockMvc.perform(post("/api/applications/CMDB/install").session(admin)).andExpect(status().isOk());
		String tables = body(getJson(admin, "/api/tables"));
		String eventTable = tableId(tables, "Operational event");
		String itemTable = tableId(tables, "Configuration item");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Upgrade Agent", "agent@upgrade.event", "upgrade.event.agent", "IT_AGENT");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"upgrade.event.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());
		MockHttpSession agent = login("/api/auth/login", "upgrade_event", "upgrade.event.agent", "person12345");
		mockMvc.perform(post("/api/tables/" + eventTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The fan is loud","equipment":"Lobby laptop"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("EVT0001001"));
		MvcResult item = mockMvc.perform(post("/api/tables/" + itemTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Lobby laptop"}}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String itemId = com.jayway.jsonpath.JsonPath.read(item.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/applications/ITOM/upgrade").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));
		String kept = body(getJson(agent, "/api/tables/" + eventTable + "/records"));
		assertEquals("The fan is loud", first(com.jayway.jsonpath.JsonPath.read(kept, "$[?(@.values.number == 'EVT0001001')].values.short_description")));
		String eventId = first(com.jayway.jsonpath.JsonPath.read(kept, "$[?(@.values.number == 'EVT0001001')].id"));
		mockMvc.perform(put("/api/tables/" + eventTable + "/records/" + eventId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"The fan is loud","state":"Open","equipment":"Lobby laptop","configuration_item":"%s"}}
								""".formatted(itemId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("EVT0001001"))
				.andExpect(jsonPath("$.values.configuration_item").value(itemId));
	}

	private void installVersion(int versionNumber, String slug, String username) {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			CustomerInstance instance = instanceRepository.findBySlug(slug).orElseThrow();
			PlatformUser admin = userRepository.findByInstanceIdAndUsername(instance.getId(), username).orElseThrow();
			admin.getInstance().getId();
			packageInstaller.apply(new PlatformPrincipal(admin, Set.of("ADMIN")), instance, versionRepository.findByCodeAndVersionNumber("ITOM", versionNumber).orElseThrow());
			InstalledApplication installed = new InstalledApplication();
			installed.setId(UUID.randomUUID());
			installed.setInstance(instance);
			installed.setCode("ITOM");
			installed.setInstalledAt(Instant.now());
			installed.setVersionNumber(versionNumber);
			installedRepository.save(installed);
		});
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
				.andExpect(status().isOk());
	}

	private String person(MockHttpSession admin, String name, String email, String username, String role) throws Exception {
		return com.jayway.jsonpath.JsonPath.read(mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"%s","email":"%s","username":"%s","password":"person12345","active":true,"roles":["%s"]}
								""".formatted(name, email, username, role)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private String groupId(MockHttpSession admin, String name) throws Exception {
		return first(com.jayway.jsonpath.JsonPath.read(body(getJson(admin, "/api/directory/groups")), "$[?(@.name == '" + name + "')].id"));
	}

	private String tableId(String json, String label) {
		return first(com.jayway.jsonpath.JsonPath.read(json, "$[?(@.label == '" + label + "')].id"));
	}

	private String first(Object value) {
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
