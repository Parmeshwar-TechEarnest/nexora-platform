package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/import-sets")
public class ImportSetController {

	private final ImportSetService importSetService;

	public ImportSetController(ImportSetService importSetService) {
		this.importSetService = importSetService;
	}

	@PostMapping
	public ImportSetResponse create(Authentication authentication, @Valid @RequestBody CreateImportSetRequest request) {
		return importSetService.create(principal(authentication), request);
	}

	@GetMapping("/{id}")
	public ImportSetResponse get(Authentication authentication, @PathVariable UUID id) {
		return importSetService.get(principal(authentication), id);
	}

	@PostMapping("/{id}/rows")
	public ImportSetResponse stage(Authentication authentication, @PathVariable UUID id, @Valid @RequestBody StageRowsRequest request) {
		return importSetService.stage(principal(authentication), id, request);
	}

	@PutMapping("/{id}/map")
	public ImportSetResponse map(Authentication authentication, @PathVariable UUID id, @Valid @RequestBody SaveImportMapRequest request) {
		return importSetService.map(principal(authentication), id, request);
	}

	@PostMapping("/{id}/run")
	public ImportSetResponse run(Authentication authentication, @PathVariable UUID id) {
		return importSetService.run(principal(authentication), id);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
