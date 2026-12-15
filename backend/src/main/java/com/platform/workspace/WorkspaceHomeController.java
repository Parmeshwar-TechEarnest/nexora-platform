package com.platform.workspace;

import com.platform.auth.PlatformPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/workspace")
public class WorkspaceHomeController {

	private final WorkspaceHomeService workspaceHomeService;

	public WorkspaceHomeController(WorkspaceHomeService workspaceHomeService) {
		this.workspaceHomeService = workspaceHomeService;
	}

	@GetMapping("/home")
	public WorkspaceHomeResponse home(Authentication authentication) {
		if (!(authentication.getPrincipal() instanceof PlatformPrincipal principal)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
		}
		return workspaceHomeService.home(principal);
	}
}
