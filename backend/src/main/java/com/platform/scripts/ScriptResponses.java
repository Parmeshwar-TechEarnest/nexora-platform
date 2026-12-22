package com.platform.scripts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ScriptResponses {

	private ScriptResponses() {
	}

	public record RunScriptResponse(
			boolean success,
			String result,
			String error,
			List<String> output
	) {
	}

	public record ScriptIncludeResponse(
			UUID id,
			String name,
			String apiName,
			String description,
			String script,
			boolean clientCallable,
			boolean active,
			Instant updatedAt
	) {
	}

	public record ScriptLogResponse(
			UUID id,
			String sourceType,
			String sourceName,
			String level,
			String message,
			Instant createdAt
	) {
	}
}
