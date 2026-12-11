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
class CmdbFlowTest {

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
	void theServiceDeskRecordsAPieceOfEquipment() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Gear Harbor", "gear.admin", "[\"CMDB\"]");
		create(operator, "Plain Harbor", "plain.admin", "[\"HRSD\"]");

		MockHttpSession blocked = login("/api/auth/login", "plain_harbor", "plain.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/CMDB/install").session(blocked))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("CMDB is not included in the subscription"));

		MockHttpSession admin = login("/api/auth/login", "gear_harbor", "gear.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/CMDB/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));

		String tables = body(getJson(admin, "/api/tables"));
		String itemTable = tableId(tables, "Configuration item");
		String linkTable = tableId(tables, "Relationship");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Gear Agent", "agent@gear.test", "gear.agent", "IT_AGENT");
		person(admin, "Gear Employee", "employee@gear.test", "gear.employee", "EMPLOYEE");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"gear.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());

		MockHttpSession agent = login("/api/auth/login", "gear_harbor", "gear.agent", "person12345");
		MockHttpSession employee = login("/api/auth/login", "gear_harbor", "gear.employee", "person12345");
		MvcResult opened = mockMvc.perform(post("/api/tables/" + itemTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Lobby laptop","serial_number":"SN-100","model":"Notebook"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("CI0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.serial_number").value("SN-100"))
				.andExpect(jsonPath("$.values.model").value("Notebook"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andReturn();
		String itemId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/tables/" + itemTable + "/records/" + itemId).session(employee))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/tables/" + itemTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Employee laptop"}}
								"""))
				.andExpect(status().isForbidden());

		MvcResult printer = mockMvc.perform(post("/api/tables/" + itemTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Front desk printer","serial_number":"SN-200","model":"Laser"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("CI0001002"))
				.andReturn();
		String printerId = com.jayway.jsonpath.JsonPath.read(printer.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/tables/" + linkTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"from":"%s","to":"%s","type":"Connected to"}}
								""".formatted(itemId, printerId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.type").value("Connected to"))
				.andExpect(jsonPath("$.values.from").value(itemId))
				.andExpect(jsonPath("$.values.to").value(printerId));
		String fromLaptop = body(getJson(agent, "/api/tables/" + itemTable + "/records/" + itemId + "/related"));
		assertEquals("Connected to", first(com.jayway.jsonpath.JsonPath.read(fromLaptop, "$[?(@.label == 'Relationships')].records[0].values.type")));
		assertEquals(printerId, first(com.jayway.jsonpath.JsonPath.read(fromLaptop, "$[?(@.label == 'Relationships')].records[0].values.to")));
		String usedByPrinter = body(getJson(agent, "/api/tables/" + itemTable + "/records/" + printerId + "/related"));
		assertEquals(itemId, first(com.jayway.jsonpath.JsonPath.read(usedByPrinter, "$[?(@.label == 'Used by')].records[0].values.from")));
		mockMvc.perform(get("/api/tables/" + linkTable + "/records").session(employee))
				.andExpect(status().isForbidden());
	}

	@Test
	void anUpgradeAddsRelationshipsAndKeepsTheItem() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Upgrade Gear", "upgrade.gear", "[\"CMDB\"]");
		installVersion(1, "upgrade_gear", "upgrade.gear");

		MockHttpSession admin = login("/api/auth/login", "upgrade_gear", "upgrade.gear", "harbor12345");
		String tables = body(getJson(admin, "/api/tables"));
		String itemTable = tableId(tables, "Configuration item");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Upgrade Agent", "agent@upgrade.gear", "upgrade.agent", "IT_AGENT");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"upgrade.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());
		MockHttpSession agent = login("/api/auth/login", "upgrade_gear", "upgrade.agent", "person12345");
		mockMvc.perform(post("/api/tables/" + itemTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Store router","serial_number":"SN-300"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("CI0001001"));

		mockMvc.perform(post("/api/applications/CMDB/upgrade").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));
		String kept = body(getJson(agent, "/api/tables/" + itemTable + "/records"));
		assertEquals("Store router", first(com.jayway.jsonpath.JsonPath.read(kept, "$[?(@.values.number == 'CI0001001')].values.short_description")));
		tableId(body(getJson(admin, "/api/tables")), "Relationship");
	}

	private void installVersion(int versionNumber, String slug, String username) {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			CustomerInstance instance = instanceRepository.findBySlug(slug).orElseThrow();
			PlatformUser admin = userRepository.findByInstanceIdAndUsername(instance.getId(), username).orElseThrow();
			admin.getInstance().getId();
			packageInstaller.apply(new PlatformPrincipal(admin, Set.of("ADMIN")), instance, versionRepository.findByCodeAndVersionNumber("CMDB", versionNumber).orElseThrow());
			InstalledApplication installed = new InstalledApplication();
			installed.setId(UUID.randomUUID());
			installed.setInstance(instance);
			installed.setCode("CMDB");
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
