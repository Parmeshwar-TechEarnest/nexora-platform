package com.platform.journeys;

import com.platform.auth.PlatformPrincipal;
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
@RequestMapping("/api/journeys")
public class JourneyController {

	private final JourneyDesignerService journeyDesignerService;

	public JourneyController(JourneyDesignerService journeyDesignerService) {
		this.journeyDesignerService = journeyDesignerService;
	}

	@GetMapping
	public List<JourneyResponse> list(Authentication authentication) {
		return journeyDesignerService.list(principal(authentication));
	}

	@PutMapping("/{journeyId}/steps")
	public JourneyResponse saveSteps(
			Authentication authentication,
			@PathVariable UUID journeyId,
			@RequestBody SaveJourneyStepsRequest request
	) {
		return journeyDesignerService.saveSteps(principal(authentication), journeyId, request);
	}

	@PostMapping("/{journeyId}/export")
	public JourneyExportResponse export(
			Authentication authentication,
			@PathVariable UUID journeyId,
			@RequestBody(required = false) ExportJourneyRequest request
	) {
		return journeyDesignerService.export(principal(authentication), journeyId, request);
	}

	@GetMapping("/{journeyId}/runs")
	public List<JourneyRunSummaryResponse> runs(Authentication authentication, @PathVariable UUID journeyId) {
		return journeyDesignerService.listRuns(principal(authentication), journeyId);
	}

	@GetMapping("/runs/{runId}")
	public JourneyRunOverlayResponse overlay(Authentication authentication, @PathVariable UUID runId) {
		return journeyDesignerService.overlay(principal(authentication), runId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
