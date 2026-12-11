package com.platform;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomerTlsScriptTest {

	@Test
	void theCustomerHttpsScriptsArePresent() throws Exception {
		Path root = Path.of("").toAbsolutePath();
		if (!Files.isDirectory(root.resolve("scripts"))) {
			root = root.getParent();
		}
		assertTrue(Files.isRegularFile(root.resolve("scripts/prepare-customer-tls.ps1")));
		assertTrue(Files.isRegularFile(root.resolve("scripts/serve-customer-https.mjs")));
		assertTrue(Files.isRegularFile(root.resolve("scripts/start-customer-https.ps1")));
		String runbook = Files.readString(root.resolve("docs/runbook.md"));
		assertTrue(runbook.contains("platform.local"));
		assertTrue(runbook.contains("start-customer-https.ps1"));
		assertTrue(runbook.contains("Secure session cookie"));
	}

}
