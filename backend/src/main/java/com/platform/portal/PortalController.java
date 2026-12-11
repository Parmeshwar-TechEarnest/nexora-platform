package com.platform.portal;

import com.platform.auth.PlatformPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/portal")
public class PortalController {

	private final PortalLayoutService layoutService;

	public PortalController(PortalLayoutService layoutService) {
		this.layoutService = layoutService;
	}

	@GetMapping("/layout")
	public PortalLayoutResponse layout(Authentication authentication) {
		return layoutService.layout(principal(authentication));
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
