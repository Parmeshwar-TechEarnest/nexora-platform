package com.platform.hr;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/hr")
public class HrPortalController {

	private final HrPortalService portalService;

	public HrPortalController(HrPortalService portalService) {
		this.portalService = portalService;
	}

	@GetMapping("/services")
	public List<HrServiceResponse> services(Authentication authentication) {
		return portalService.services(principal(authentication));
	}

	@GetMapping("/people")
	public List<HrPersonResponse> people(Authentication authentication) {
		return portalService.people(principal(authentication));
	}

	@GetMapping("/cases")
	public List<HrCaseSummary> cases(Authentication authentication) {
		return portalService.cases(principal(authentication));
	}

	@PostMapping("/cases")
	public HrCaseResponse open(Authentication authentication, @Valid @RequestBody OpenCaseRequest request) {
		return portalService.open(principal(authentication), request);
	}

	@GetMapping("/cases/{caseId}")
	public HrCaseResponse get(Authentication authentication, @PathVariable UUID caseId) {
		return portalService.get(principal(authentication), caseId);
	}

	@PostMapping("/cases/{caseId}/notes")
	public HrCaseResponse addNote(
			Authentication authentication,
			@PathVariable UUID caseId,
			@Valid @RequestBody AddNoteRequest request
	) {
		return portalService.addNote(principal(authentication), caseId, request);
	}

	@PutMapping("/cases/{caseId}")
	public HrCaseResponse updateState(
			Authentication authentication,
			@PathVariable UUID caseId,
			@Valid @RequestBody UpdateCaseRequest request
	) {
		return portalService.updateState(principal(authentication), caseId, request);
	}

	@PostMapping("/onboarding")
	public HrCaseResponse startOnboarding(Authentication authentication, @Valid @RequestBody StartOnboardingRequest request) {
		return portalService.startOnboarding(principal(authentication), request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
