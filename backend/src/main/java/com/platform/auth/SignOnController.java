package com.platform.auth;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sign-on")
public class SignOnController {

	private final SignOnService signOnService;

	public SignOnController(SignOnService signOnService) {
		this.signOnService = signOnService;
	}

	@GetMapping
	public SignOnResponse view(Authentication authentication) {
		return signOnService.view(principal(authentication));
	}

	@PutMapping
	public SignOnResponse save(Authentication authentication, @RequestBody SaveSignOnRequest request) {
		return signOnService.save(principal(authentication), request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
