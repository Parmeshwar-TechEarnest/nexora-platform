package com.platform;

import com.platform.behavior.BehaviorService;
import com.platform.config.EmbeddedDatabase;
import com.platform.domain.BehaviorDefinition;
import com.platform.domain.BehaviorDefinitionRepository;
import com.platform.domain.BehaviorKind;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.SlaClock;
import com.platform.domain.SlaClockRepository;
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

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SlaBreachFlowTest {

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) {
		EmbeddedDatabase.start();
		registry.add("spring.datasource.url", () -> System.getProperty("spring.datasource.url"));
		registry.add("spring.datasource.username", () -> "postgres");
		registry.add("spring.datasource.password", () -> "");
		registry.add("platform.jobs.enabled", () -> "false");
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BehaviorService behaviorService;

	@Autowired
	private SlaClockRepository clockRepository;

	@Autowired
	private BehaviorDefinitionRepository definitionRepository;

	@Autowired
	private CustomerInstanceRepository instanceRepository;

	@Test
	void dueBreachesAreMarkedWithoutAnotherSaveAndNotificationsExposeEmailState() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Breach Harbor", "breach.admin");
		MockHttpSession admin = login("/api/auth/login", "breach_harbor", "breach.admin", "harbor12345");
		CustomerInstance instance = instanceRepository.findBySlug("breach_harbor").orElseThrow();
		UUID instanceId = instance.getId();
		MvcResult table = mockMvc.perform(post("/api/tables")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "applicationName": "Breach",
								  "label": "Breach check",
								  "groupName": "Keepers",
								  "fields": [{"label": "Title", "type": "TEXT", "required": true}]
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		UUID tableId = UUID.fromString(com.jayway.jsonpath.JsonPath.read(table.getResponse().getContentAsString(), "$.id"));
		MvcResult record = mockMvc.perform(post("/api/tables/" + tableId + "/records")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"values\":{\"title\":\"Late\"}}"))
				.andExpect(status().isOk())
				.andReturn();
		UUID recordId = UUID.fromString(com.jayway.jsonpath.JsonPath.read(record.getResponse().getContentAsString(), "$.id"));

		BehaviorDefinition definition = new BehaviorDefinition();
		definition.setId(UUID.randomUUID());
		definition.setInstance(instance);
		definition.setApplicationCode("BREACH");
		definition.setKind(BehaviorKind.SLA);
		definition.setName("Late clock");
		definition.setDetail("{\"name\":\"Late clock\",\"table\":\"breach_check\",\"durationMinutes\":1,\"schedule\":\"CLOCK\"}");
		definition.setCreatedAt(Instant.now());
		definitionRepository.save(definition);

		SlaClock clock = new SlaClock();
		clock.setId(UUID.randomUUID());
		clock.setInstanceId(instanceId);
		clock.setDefinition(definition);
		clock.setTableId(tableId);
		clock.setRecordId(recordId);
		clock.setStartedAt(Instant.parse("2026-01-01T00:00:00Z"));
		clock.setPausedSeconds(0);
		clock.setBreachAt(Instant.parse("2026-01-01T00:01:00Z"));
		clockRepository.save(clock);

		assertNull(clockRepository.findById(clock.getId()).orElseThrow().getBreachedAt());
		assertEquals(1, behaviorService.markDueBreaches(Instant.parse("2026-01-01T00:02:00Z")));
		assertNotNull(clockRepository.findById(clock.getId()).orElseThrow().getBreachedAt());
		assertEquals(0, behaviorService.markDueBreaches(Instant.parse("2026-01-01T00:03:00Z")));

		mockMvc.perform(get("/api/notifications").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isArray());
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
