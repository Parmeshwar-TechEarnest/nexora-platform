package com.platform.integration;

import com.platform.auth.PlatformPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/integration")
public class OutboundController {

	private final OutboundService outboundService;

	public OutboundController(OutboundService outboundService) {
		this.outboundService = outboundService;
	}

	@GetMapping
	public OutboundAddressResponse address(Authentication authentication) {
		return outboundService.address(principal(authentication));
	}

	@PutMapping
	public OutboundAddressResponse save(Authentication authentication, @RequestBody OutboundAddressRequest request) {
		String address = request == null ? "" : request.address();
		return outboundService.save(principal(authentication), address);
	}

	@GetMapping("/endpoints")
	public List<OutboundEndpointResponse> endpoints(Authentication authentication) {
		return outboundService.listEndpoints(principal(authentication));
	}

	@PostMapping("/endpoints")
	public OutboundEndpointResponse createEndpoint(
			Authentication authentication,
			@RequestBody OutboundEndpointRequest request
	) {
		return outboundService.createEndpoint(principal(authentication), request);
	}

	@DeleteMapping("/endpoints/{endpointId}")
	public void deleteEndpoint(Authentication authentication, @PathVariable UUID endpointId) {
		outboundService.deleteEndpoint(principal(authentication), endpointId);
	}

	@GetMapping("/calls")
	public List<OutboundCallResponse> calls(Authentication authentication) {
		return outboundService.listCalls(principal(authentication));
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
