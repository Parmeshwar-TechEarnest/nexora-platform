package com.platform.hris;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/hris")
public class HrisController {

	private final HrisInboundService inboundService;

	public HrisController(HrisInboundService inboundService) {
		this.inboundService = inboundService;
	}

	@PostMapping("/connectors/{connectorId}/inbound")
	public HrisInboundResponse inbound(
			Authentication authentication,
			@PathVariable UUID connectorId,
			@Valid @RequestBody HrisInboundRequest request
	) {
		return inboundService.inbound(principal(authentication), connectorId, request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
