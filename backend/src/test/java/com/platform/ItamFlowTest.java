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
class ItamFlowTest {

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
	void theServiceDeskRecordsAHardwareAsset() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Asset Harbor", "asset.admin", "[\"ITAM\"]");
		create(operator, "Plain Asset", "plain.asset", "[\"HRSD\"]");

		MockHttpSession blocked = login("/api/auth/login", "plain_asset", "plain.asset", "harbor12345");
		mockMvc.perform(post("/api/applications/ITAM/install").session(blocked))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("IT Asset Management is not included in the subscription"));

		MockHttpSession admin = login("/api/auth/login", "asset_harbor", "asset.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/ITAM/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(3));

		String tables = body(getJson(admin, "/api/tables"));
		String assetTable = tableId(tables, "Hardware asset");
		String softwareTable = tableId(tables, "Software asset");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Asset Agent", "agent@asset.test", "asset.agent", "IT_AGENT");
		person(admin, "Asset Employee", "employee@asset.test", "asset.employee", "EMPLOYEE");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"asset.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());

		MockHttpSession agent = login("/api/auth/login", "asset_harbor", "asset.agent", "person12345");
		MockHttpSession employee = login("/api/auth/login", "asset_harbor", "asset.employee", "person12345");
		mockMvc.perform(post("/api/tables/" + assetTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Lobby laptop","serial_number":"SN-100","model":"Notebook"}}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Asset tag is required"));
		MvcResult opened = mockMvc.perform(post("/api/tables/" + assetTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Lobby laptop","asset_tag":"AT-100","serial_number":"SN-100","model":"Notebook"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("AST0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.asset_tag").value("AT-100"))
				.andExpect(jsonPath("$.values.serial_number").value("SN-100"))
				.andExpect(jsonPath("$.values.model").value("Notebook"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andReturn();
		String assetId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/tables/" + assetTable + "/records/" + assetId).session(employee))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/tables/" + assetTable + "/records")
						.session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Employee laptop","asset_tag":"AT-200"}}
								"""))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/tables/" + softwareTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Office suite","version":"2026"}}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Publisher is required"));
		MvcResult software = mockMvc.perform(post("/api/tables/" + softwareTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Office suite","publisher":"Northwind","version":"2026"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("SFT0001001"))
				.andExpect(jsonPath("$.values.state").value("Open"))
				.andExpect(jsonPath("$.values.publisher").value("Northwind"))
				.andExpect(jsonPath("$.values.version").value("2026"))
				.andExpect(jsonPath("$.values.assignment_group").value(desk))
				.andReturn();
		String softwareId = com.jayway.jsonpath.JsonPath.read(software.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/tables/" + softwareTable + "/records/" + softwareId).session(employee))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/tables/" + assetTable + "/records/" + assetId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Lobby laptop","state":"Open","asset_tag":"AT-100","serial_number":"SN-100","model":"Notebook","lifecycle":"Lost"}}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Lifecycle must be one of the choices"));
		mockMvc.perform(put("/api/tables/" + assetTable + "/records/" + assetId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Lobby laptop","state":"Open","asset_tag":"AT-100","serial_number":"SN-100","model":"Notebook","lifecycle":"In use"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("AST0001001"))
				.andExpect(jsonPath("$.values.asset_tag").value("AT-100"))
				.andExpect(jsonPath("$.values.lifecycle").value("In use"));
		mockMvc.perform(put("/api/tables/" + softwareTable + "/records/" + softwareId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Office suite","state":"Open","publisher":"Northwind","version":"2026","lifecycle":"Retired"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("SFT0001001"))
				.andExpect(jsonPath("$.values.publisher").value("Northwind"))
				.andExpect(jsonPath("$.values.lifecycle").value("Retired"));
	}

	@Test
	void anUpgradeAddsSoftwareAndKeepsTheHardware() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Upgrade Asset", "upgrade.asset", "[\"ITAM\"]");
		installVersion(1, "upgrade_asset", "upgrade.asset");

		MockHttpSession admin = login("/api/auth/login", "upgrade_asset", "upgrade.asset", "harbor12345");
		String assetTable = tableId(body(getJson(admin, "/api/tables")), "Hardware asset");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Upgrade Agent", "agent@upgrade.asset", "upgrade.asset.agent", "IT_AGENT");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"upgrade.asset.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());
		MockHttpSession agent = login("/api/auth/login", "upgrade_asset", "upgrade.asset.agent", "person12345");
		mockMvc.perform(post("/api/tables/" + assetTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Store laptop","asset_tag":"AT-300"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("AST0001001"));

		mockMvc.perform(post("/api/applications/ITAM/upgrade").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(3));
		String kept = body(getJson(agent, "/api/tables/" + assetTable + "/records"));
		assertEquals("Store laptop", first(com.jayway.jsonpath.JsonPath.read(kept, "$[?(@.values.number == 'AST0001001')].values.short_description")));
		assertEquals("", first(com.jayway.jsonpath.JsonPath.read(kept, "$[?(@.values.number == 'AST0001001')].values.lifecycle")));
		tableId(body(getJson(admin, "/api/tables")), "Software asset");
	}

	@Test
	void anUpgradeAddsLifecycleAndKeepsBothAssets() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Lifecycle Asset", "lifecycle.asset", "[\"ITAM\"]");
		installVersion(2, "lifecycle_asset", "lifecycle.asset");

		MockHttpSession admin = login("/api/auth/login", "lifecycle_asset", "lifecycle.asset", "harbor12345");
		String tables = body(getJson(admin, "/api/tables"));
		String assetTable = tableId(tables, "Hardware asset");
		String softwareTable = tableId(tables, "Software asset");
		String desk = groupId(admin, "Service Desk");
		person(admin, "Lifecycle Agent", "agent@lifecycle.asset", "lifecycle.asset.agent", "IT_AGENT");
		mockMvc.perform(put("/api/directory/groups/" + desk)
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"members\":[\"lifecycle.asset.agent\"],\"roles\":[]}"))
				.andExpect(status().isOk());
		MockHttpSession agent = login("/api/auth/login", "lifecycle_asset", "lifecycle.asset.agent", "person12345");
		MvcResult hardware = mockMvc.perform(post("/api/tables/" + assetTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Stock laptop","asset_tag":"AT-400"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("AST0001001"))
				.andReturn();
		String assetId = com.jayway.jsonpath.JsonPath.read(hardware.getResponse().getContentAsString(), "$.id");
		MvcResult software = mockMvc.perform(post("/api/tables/" + softwareTable + "/records")
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Drawing tool","publisher":"Northwind","version":"2"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("SFT0001001"))
				.andReturn();
		String softwareId = com.jayway.jsonpath.JsonPath.read(software.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(post("/api/applications/ITAM/upgrade").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(3));
		mockMvc.perform(put("/api/tables/" + assetTable + "/records/" + assetId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Stock laptop","state":"Open","asset_tag":"AT-400","lifecycle":"In use"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("AST0001001"))
				.andExpect(jsonPath("$.values.short_description").value("Stock laptop"))
				.andExpect(jsonPath("$.values.asset_tag").value("AT-400"))
				.andExpect(jsonPath("$.values.lifecycle").value("In use"));
		mockMvc.perform(put("/api/tables/" + softwareTable + "/records/" + softwareId)
						.session(agent)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"values":{"short_description":"Drawing tool","state":"Open","publisher":"Northwind","version":"2","lifecycle":"Retired"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.values.number").value("SFT0001001"))
				.andExpect(jsonPath("$.values.publisher").value("Northwind"))
				.andExpect(jsonPath("$.values.lifecycle").value("Retired"));
	}

	private void installVersion(int versionNumber, String slug, String username) {
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			CustomerInstance instance = instanceRepository.findBySlug(slug).orElseThrow();
			PlatformUser admin = userRepository.findByInstanceIdAndUsername(instance.getId(), username).orElseThrow();
			admin.getInstance().getId();
			packageInstaller.apply(new PlatformPrincipal(admin, Set.of("ADMIN")), instance, versionRepository.findByCodeAndVersionNumber("ITAM", versionNumber).orElseThrow());
			InstalledApplication installed = new InstalledApplication();
			installed.setId(UUID.randomUUID());
			installed.setInstance(instance);
			installed.setCode("ITAM");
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
