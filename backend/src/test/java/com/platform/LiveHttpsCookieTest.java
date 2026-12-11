package com.platform;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class LiveHttpsCookieTest {

	@Test
	@SuppressWarnings("unchecked")
	void theLiveProfileMarksTheSessionCookieSecure() throws Exception {
		try (InputStream stream = getClass().getResourceAsStream("/application-live.yml")) {
			assertNotNull(stream);
			Map<String, Object> root = new Yaml().load(stream);
			Map<String, Object> server = (Map<String, Object>) root.get("server");
			Map<String, Object> servlet = (Map<String, Object>) server.get("servlet");
			Map<String, Object> session = (Map<String, Object>) servlet.get("session");
			Map<String, Object> cookie = (Map<String, Object>) session.get("cookie");
			assertEquals(Boolean.TRUE, cookie.get("secure"));
			assertEquals(Boolean.TRUE, cookie.get("http-only"));
			assertEquals("lax", cookie.get("same-site"));
		}
	}

}