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

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HrCatalogDepthFlowTest {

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
	void hrsdV6ShipsAtLeastTenCatalogItemsWithTopicsAndFulfillment() throws Exception {
		MockHttpSession operator = login("/api/operator/login", null, "operator", "operator123");
		mockMvc.perform(post("/api/operator/instances")
						.session(operator)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "clientName": "Depth Harbor",
								  "instanceName": "Depth Harbor",
								  "adminUsername": "depth.admin",
								  "adminPassword": "harbor12345",
								  "adminDisplayName": "Depth Admin",
								  "products": ["HRSD"]
								}
								"""))
				.andExpect(status().isOk());

		MockHttpSession admin = login("/api/auth/login", "depth_harbor", "depth.admin", "harbor12345");
		mockMvc.perform(post("/api/applications/HRSD/install").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(13));

		MvcResult catalogs = mockMvc.perform(get("/api/catalogs").session(admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.name == 'HR services')].items.length()").value(hasItem(greaterThanOrEqualTo(10))))
				.andExpect(jsonPath("$[?(@.name == 'HR services')].items[*].name").value(hasItem("Leave request")))
				.andExpect(jsonPath("$[?(@.name == 'HR services')].items[*].name").value(hasItem("Bank details update")))
				.andExpect(jsonPath("$[?(@.name == 'HR services')].items[*].name").value(hasItem("Equipment return")))
				.andExpect(jsonPath("$[?(@.name == 'HR services')].items[*].topic").value(hasItem("Benefits")))
				.andExpect(jsonPath("$[?(@.name == 'HR services')].items[*].topic").value(hasItem("Payroll")))
				.andReturn();

		String itemId = com.jayway.jsonpath.JsonPath.read(
				catalogs.getResponse().getContentAsString(),
				"$[?(@.name == 'HR services')].items[?(@.name == 'Leave request')].id"
		).toString().replaceAll("[\\[\\]\"]", "");

		mockMvc.perform(post("/api/catalogs/items/" + itemId + "/submit")
						.session(admin)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "answers": {
								    "Leave type": "Annual",
								    "Start date": "2026-12-20",
								    "End date": "2026-12-24",
								    "Reason": "Family travel"
								  },
								  "comment": "Please approve"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.requestNumber").isNotEmpty())
				.andExpect(jsonPath("$.fulfillment.length()").value(greaterThanOrEqualTo(1)));
	}

	private MockHttpSession login(String path, String instanceSlug, String username, String password) throws Exception {
		String body = instanceSlug == null
				? "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)
				: "{\"instanceSlug\":\"%s\",\"username\":\"%s\",\"password\":\"%s\"}".formatted(instanceSlug, username, password);
		MvcResult result = mockMvc.perform(post(path)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
