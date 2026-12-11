package com.platform.updates;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/update-sets")
public class UpdateSetController {

	private final UpdateSetService updateSetService;

	public UpdateSetController(UpdateSetService updateSetService) {
		this.updateSetService = updateSetService;
	}

	@GetMapping
	public List<UpdateSetResponse> list(Authentication authentication) {
		return updateSetService.list(principal(authentication));
	}

	@PostMapping
	public UpdateSetResponse create(Authentication authentication, @Valid @RequestBody CreateUpdateSetRequest request) {
		return updateSetService.create(principal(authentication), request);
	}

	@GetMapping("/{id}")
	public UpdateSetResponse get(Authentication authentication, @PathVariable UUID id) {
		return updateSetService.get(principal(authentication), id);
	}

	@PostMapping("/{id}/capture")
	public UpdateSetResponse capture(Authentication authentication, @PathVariable UUID id) {
		return updateSetService.capture(principal(authentication), id);
	}

	@PostMapping("/{id}/changes")
	public UpdateSetResponse addChange(Authentication authentication, @PathVariable UUID id, @Valid @RequestBody AddChangeRequest request) {
		return updateSetService.addChange(principal(authentication), id, request);
	}

	@PostMapping("/{id}/import")
	public UpdateSetResponse importSet(Authentication authentication, @PathVariable UUID id) {
		return updateSetService.importSet(principal(authentication), id);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
