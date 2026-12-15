package com.platform.catalog;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClientScriptSafetyTest {

	@Test
	void allowsGFormOnly() {
		assertDoesNotThrow(() -> ClientScriptService.rejectUnsafe(
				"g_form.setValue('priority', g_form.getValue(control));"
		));
	}

	@Test
	void blocksFetch() {
		assertThrows(ResponseStatusException.class, () -> ClientScriptService.rejectUnsafe("fetch('/x')"));
	}

	@Test
	void blocksEval() {
		assertThrows(ResponseStatusException.class, () -> ClientScriptService.rejectUnsafe("eval('1')"));
	}

}
