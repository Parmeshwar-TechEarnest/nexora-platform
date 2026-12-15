package com.platform.esign;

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

import java.util.UUID;

@RestController
@RequestMapping("/api/esign")
public class EsignController {

	private final EsignService esignService;

	public EsignController(EsignService esignService) {
		this.esignService = esignService;
	}

	@GetMapping("/config")
	public EsignConfigResponse config(Authentication authentication) {
		return esignService.config(principal(authentication));
	}

	@PutMapping("/config")
	public EsignConfigResponse saveConfig(Authentication authentication, @RequestBody EsignConfigRequest request) {
		return esignService.saveConfig(principal(authentication), request);
	}

	@PostMapping("/letters/{letterId}/send")
	public EsignSendResponse send(Authentication authentication, @PathVariable UUID letterId) {
		return esignService.send(principal(authentication), letterId);
	}

	@PostMapping("/callback")
	public EsignSendResponse callback(Authentication authentication, @Valid @RequestBody EsignCallbackRequest request) {
		return esignService.callback(principal(authentication), request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
