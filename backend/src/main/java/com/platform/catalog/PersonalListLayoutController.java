package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/tables/{tableId}/personal-list")
public class PersonalListLayoutController {

	private final PersonalListLayoutService personalListLayoutService;

	public PersonalListLayoutController(PersonalListLayoutService personalListLayoutService) {
		this.personalListLayoutService = personalListLayoutService;
	}

	@GetMapping
	public PersonalListLayoutResponse get(Authentication authentication, @PathVariable UUID tableId) {
		return personalListLayoutService.get(principal(authentication), tableId);
	}

	@PutMapping
	public PersonalListLayoutResponse save(
			Authentication authentication,
			@PathVariable UUID tableId,
			@RequestBody SavePersonalListRequest request
	) {
		return personalListLayoutService.save(principal(authentication), tableId, request);
	}

	@DeleteMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void reset(Authentication authentication, @PathVariable UUID tableId) {
		personalListLayoutService.reset(principal(authentication), tableId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication != null && authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
