package com.platform.scripts;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/scripts")
public class ScriptController {

	private final ScriptEngineService scriptEngineService;

	public ScriptController(ScriptEngineService scriptEngineService) {
		this.scriptEngineService = scriptEngineService;
	}

	@PostMapping("/run")
	public ScriptResponses.RunScriptResponse run(
			Authentication authentication,
			@Valid @RequestBody ScriptRequests.RunScriptRequest request
	) {
		return scriptEngineService.run(principal(authentication), request);
	}

	@GetMapping("/includes")
	public List<ScriptResponses.ScriptIncludeResponse> includes(Authentication authentication) {
		return scriptEngineService.listIncludes(principal(authentication));
	}

	@PostMapping("/includes")
	public ScriptResponses.ScriptIncludeResponse saveInclude(
			Authentication authentication,
			@Valid @RequestBody ScriptRequests.SaveScriptIncludeRequest request
	) {
		return scriptEngineService.saveInclude(principal(authentication), request);
	}

	@GetMapping("/logs")
	public List<ScriptResponses.ScriptLogResponse> logs(Authentication authentication) {
		return scriptEngineService.listLogs(principal(authentication));
	}

	@PostMapping("/glide-ajax")
	public ScriptResponses.RunScriptResponse glideAjax(
			Authentication authentication,
			@Valid @RequestBody ScriptRequests.GlideAjaxRequest request
	) {
		return scriptEngineService.runGlideAjax(principal(authentication), request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}
}
