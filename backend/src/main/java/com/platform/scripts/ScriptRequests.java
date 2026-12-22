package com.platform.scripts;

import jakarta.validation.constraints.NotBlank;

public final class ScriptRequests {

	private ScriptRequests() {
	}

	public record RunScriptRequest(
			@NotBlank String script,
			String sourceName
	) {
	}

	public record SaveScriptIncludeRequest(
			@NotBlank String name,
			@NotBlank String apiName,
			String description,
			@NotBlank String script,
			boolean clientCallable
	) {
	}
}
