package com.platform.schema;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/schema")
public class SchemaController {

	private final SchemaService schemaService;

	public SchemaController(SchemaService schemaService) {
		this.schemaService = schemaService;
	}

	@GetMapping("/map")
	public SchemaResponses.SchemaMapResponse schemaMap(Authentication authentication) {
		return schemaService.schemaMap(principal(authentication));
	}

	@GetMapping("/overrides")
	public List<SchemaResponses.DictionaryOverrideResponse> overrides(
			Authentication authentication,
			@RequestParam UUID tableId
	) {
		return schemaService.listOverrides(principal(authentication), tableId);
	}

	@PostMapping("/overrides")
	public SchemaResponses.DictionaryOverrideResponse saveOverride(
			Authentication authentication,
			@Valid @RequestBody SchemaRequests.SaveOverrideRequest request
	) {
		return schemaService.saveOverride(principal(authentication), request);
	}

	@GetMapping("/dependencies")
	public List<SchemaResponses.FieldDependencyResponse> dependencies(
			Authentication authentication,
			@RequestParam UUID tableId
	) {
		return schemaService.listDependencies(principal(authentication), tableId);
	}

	@PostMapping("/dependencies")
	public SchemaResponses.FieldDependencyResponse saveDependency(
			Authentication authentication,
			@Valid @RequestBody SchemaRequests.SaveDependencyRequest request
	) {
		return schemaService.saveDependency(principal(authentication), request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}
}
