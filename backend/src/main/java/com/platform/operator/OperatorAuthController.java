package com.platform.operator;

import com.platform.auth.LoginRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/operator")
public class OperatorAuthController {

	private final OperatorAuthService authService;

	public OperatorAuthController(OperatorAuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/login")
	public OperatorSession login(
			@Valid @RequestBody LoginRequest request,
			HttpServletRequest httpRequest,
			HttpServletResponse httpResponse
	) {
		return authService.login(request, httpRequest, httpResponse);
	}

	@GetMapping("/me")
	public OperatorSession me() {
		return authService.current();
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(HttpServletRequest httpRequest) {
		SecurityContextHolder.clearContext();
		var session = httpRequest.getSession(false);
		if (session != null) {
			session.invalidate();
		}
	}

}
