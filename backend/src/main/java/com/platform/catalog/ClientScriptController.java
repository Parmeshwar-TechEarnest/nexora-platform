package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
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
@RequestMapping("/api/tables/{tableId}/client-scripts")
public class ClientScriptController {

	private final ClientScriptService clientScriptService;

	public ClientScriptController(ClientScriptService clientScriptService) {
		this.clientScriptService = clientScriptService;
	}

	@GetMapping
	public List<ClientScriptResponse> list(Authentication authentication, @PathVariable UUID tableId) {
		return clientScriptService.list(principal(authentication), tableId);
	}

	@PostMapping
	public ClientScriptResponse create(
			Authentication authentication,
			@PathVariable UUID tableId,
			@RequestBody SaveClientScriptRequest request
	) {
		return clientScriptService.create(principal(authentication), tableId, request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
