package com.platform.hris;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/hris")
public class HrisController {

	private final HrisInboundService inboundService;
	private final HrisPullService pullService;
	private final HrisConflictService conflictService;

	public HrisController(
			HrisInboundService inboundService,
			HrisPullService pullService,
			HrisConflictService conflictService
	) {
		this.inboundService = inboundService;
		this.pullService = pullService;
		this.conflictService = conflictService;
	}

	@GetMapping("/adapters")
	public List<HrisAdapterResponse> adapters(Authentication authentication) {
		return pullService.listAdapters(principal(authentication));
	}

	@PostMapping("/connectors/{connectorId}/inbound")
	public HrisInboundResponse inbound(
			Authentication authentication,
			@PathVariable UUID connectorId,
			@Valid @RequestBody HrisInboundRequest request
	) {
		return inboundService.inbound(principal(authentication), connectorId, request);
	}

	@PostMapping("/connectors/{connectorId}/pull")
	public HrisPullResponse pull(Authentication authentication, @PathVariable UUID connectorId) {
		return pullService.pull(principal(authentication), connectorId);
	}

	@GetMapping("/conflicts")
	public List<HrisConflictResponse> conflicts(Authentication authentication) {
		return conflictService.listOpen(principal(authentication));
	}

	@PostMapping("/conflicts/{conflictId}/resolve")
	public HrisResolveResponse resolve(
			Authentication authentication,
			@PathVariable UUID conflictId,
			@Valid @RequestBody HrisResolveRequest request
	) {
		return conflictService.resolve(principal(authentication), conflictId, request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
