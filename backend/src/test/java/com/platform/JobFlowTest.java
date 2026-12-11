package com.platform;

import com.platform.config.EmbeddedDatabase;
import com.platform.domain.ScheduledJob;
import com.platform.domain.ScheduledJobRepository;
import com.platform.jobs.JobService;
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
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class JobFlowTest {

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
	private JobService jobService;

	@Autowired
	private ScheduledJobRepository jobRepository;

	@Test
	void aJobRunsOnceForThatCompanyWhenItsTimeArrives() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		create(operator, "Job Harbor", "job.admin", "[\"HRSD\"]");
		create(operator, "Job Other", "other.job", "[\"HRSD\"]");

		MockHttpSession admin = login("/api/auth/login", "job_harbor", "job.admin", "harbor12345");
		MockHttpSession other = login("/api/auth/login", "job_other", "other.job", "harbor12345");
		person(admin, "Job Employee", "employee@job.test", "job.employee", "EMPLOYEE");
		MockHttpSession employee = login("/api/auth/login", "job_harbor", "job.employee", "person12345");

		mockMvc.perform(post("/api/jobs").session(employee)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Morning sweep\",\"hour\":10,\"minute\":15}"))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/jobs").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"  \",\"hour\":10,\"minute\":15}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Name is required"));
		mockMvc.perform(post("/api/jobs").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Morning sweep\",\"hour\":24,\"minute\":15}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Hour must be from 0 to 23"));

		mockMvc.perform(post("/api/jobs").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Morning sweep\",\"hour\":10,\"minute\":15}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Morning sweep"))
				.andExpect(jsonPath("$.scheduleKind").value("DAILY"))
				.andExpect(jsonPath("$.action").value("RECORD_RUN"))
				.andExpect(jsonPath("$.hour").value(10))
				.andExpect(jsonPath("$.minute").value(15))
				.andExpect(jsonPath("$.runs.length()").value(0));
		mockMvc.perform(post("/api/jobs").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Later sweep\",\"hour\":10,\"minute\":16}"))
				.andExpect(status().isOk());

		Instant due = Instant.parse("2026-06-15T10:15:30Z");
		jobService.runDue(due);
		jobService.runDue(due);
		String jobs = body(getJson(admin, "/api/jobs"));
		assertEquals(List.of("Morning sweep"), com.jayway.jsonpath.JsonPath.read(jobs, "$[?(@.name == 'Morning sweep')].runs[0].name"));
		assertEquals(List.of("2026-06-15T10:15:30Z"), com.jayway.jsonpath.JsonPath.read(jobs, "$[?(@.name == 'Morning sweep')].runs[0].ranAt"));
		assertEquals(List.of(true), com.jayway.jsonpath.JsonPath.read(jobs, "$[?(@.name == 'Morning sweep')].runs[0].succeeded"));
		assertEquals(List.of(1), com.jayway.jsonpath.JsonPath.read(jobs, "$[?(@.name == 'Morning sweep')].runs.length()"));
		assertEquals(List.of(0), com.jayway.jsonpath.JsonPath.read(jobs, "$[?(@.name == 'Later sweep')].runs.length()"));

		jobService.runDue(Instant.parse("2026-06-16T10:16:00Z"));
		String nextDay = body(getJson(admin, "/api/jobs"));
		assertEquals(List.of(2), com.jayway.jsonpath.JsonPath.read(nextDay, "$[?(@.name == 'Morning sweep')].runs.length()"));
		assertEquals(List.of(1), com.jayway.jsonpath.JsonPath.read(nextDay, "$[?(@.name == 'Later sweep')].runs.length()"));

		mockMvc.perform(post("/api/jobs").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Pulse\",\"scheduleKind\":\"EVERY_MINUTES\",\"everyMinutes\":5,\"action\":\"RECORD_RUN\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.scheduleKind").value("EVERY_MINUTES"))
				.andExpect(jsonPath("$.everyMinutes").value(5));
		Instant first = Instant.parse("2026-06-17T08:00:00Z");
		jobService.runDue(first);
		jobService.runDue(Instant.parse("2026-06-17T08:04:00Z"));
		String pulse = body(getJson(admin, "/api/jobs"));
		assertEquals(List.of(1), com.jayway.jsonpath.JsonPath.read(pulse, "$[?(@.name == 'Pulse')].runs.length()"));
		jobService.runDue(Instant.parse("2026-06-17T08:05:00Z"));
		String pulseAgain = body(getJson(admin, "/api/jobs"));
		assertEquals(List.of(2), com.jayway.jsonpath.JsonPath.read(pulseAgain, "$[?(@.name == 'Pulse')].runs.length()"));

		mockMvc.perform(post("/api/jobs").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Stamp\",\"scheduleKind\":\"EVERY_MINUTES\",\"everyMinutes\":1,\"action\":\"WRITE_PROPERTY\",\"actionDetail\":\"job.last.run\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.action").value("WRITE_PROPERTY"))
				.andExpect(jsonPath("$.actionDetail").value("job.last.run"));
		Instant stampAt = Instant.parse("2026-06-17T09:00:00Z");
		jobService.runDue(stampAt);
		String stamped = body(getJson(admin, "/api/jobs"));
		assertEquals(List.of(true), com.jayway.jsonpath.JsonPath.read(stamped, "$[?(@.name == 'Stamp')].runs[0].succeeded"));
		String properties = body(getJson(admin, "/api/properties"));
		assertEquals(List.of("2026-06-17T09:00:00Z"), com.jayway.jsonpath.JsonPath.read(properties, "$[?(@.name == 'job.last.run')].value"));

		String hidden = body(getJson(other, "/api/jobs"));
		assertEquals(List.of(), com.jayway.jsonpath.JsonPath.read(hidden, "$[?(@.name == 'Morning sweep')]"));
		assertEquals(List.of(), com.jayway.jsonpath.JsonPath.read(hidden, "$[?(@.name == 'Pulse')]"));

		MvcResult brokenCreate = mockMvc.perform(post("/api/jobs").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Broken stamp\",\"hour\":11,\"minute\":0,\"action\":\"WRITE_PROPERTY\",\"actionDetail\":\"job.broken\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String brokenId = com.jayway.jsonpath.JsonPath.read(brokenCreate.getResponse().getContentAsString(), "$.id");
		ScheduledJob broken = jobRepository.findById(UUID.fromString(brokenId)).orElseThrow();
		broken.setActionDetail("");
		jobRepository.save(broken);
		jobService.runDue(Instant.parse("2026-06-18T11:00:00Z"));
		String failed = body(getJson(admin, "/api/jobs"));
		assertEquals(List.of(false), com.jayway.jsonpath.JsonPath.read(failed, "$[?(@.name == 'Broken stamp')].runs[0].succeeded"));
		assertEquals(List.of(1), com.jayway.jsonpath.JsonPath.read(failed, "$[?(@.name == 'Broken stamp')].failedRunCount"));
		assertEquals(List.of(false), com.jayway.jsonpath.JsonPath.read(failed, "$[?(@.name == 'Broken stamp')].lastSucceeded"));
		broken.setActionDetail("job.broken");
		jobRepository.save(broken);
		jobService.runDue(Instant.parse("2026-06-18T11:01:00Z"));
		String retried = body(getJson(admin, "/api/jobs"));
		assertEquals(List.of(2), com.jayway.jsonpath.JsonPath.read(retried, "$[?(@.name == 'Broken stamp')].runs.length()"));
		assertEquals(List.of(true), com.jayway.jsonpath.JsonPath.read(retried, "$[?(@.name == 'Broken stamp')].lastSucceeded"));

		MvcResult manual = mockMvc.perform(post("/api/jobs").session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Manual\",\"hour\":23,\"minute\":59}"))
				.andExpect(status().isOk())
				.andReturn();
		String manualId = com.jayway.jsonpath.JsonPath.read(manual.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(post("/api/jobs/" + manualId + "/run").session(employee)).andExpect(status().isForbidden());
		mockMvc.perform(post("/api/jobs/" + manualId + "/run").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lastSucceeded").value(true))
				.andExpect(jsonPath("$.runs.length()").value(1));
		mockMvc.perform(post("/api/jobs/" + manualId + "/run").session(other)).andExpect(status().isNotFound());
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

	private void person(MockHttpSession admin, String name, String email, String username, String role) throws Exception {
		mockMvc.perform(post("/api/directory/people")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"displayName":"%s","email":"%s","username":"%s","password":"person12345","active":true,"roles":["%s"]}
								""".formatted(name, email, username, role)))
				.andExpect(status().isOk());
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
