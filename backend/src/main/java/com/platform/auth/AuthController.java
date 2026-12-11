package com.platform.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final InstanceAuthService instanceAuthService;
	private final SignOnService signOnService;
	private final MfaService mfaService;

	public AuthController(InstanceAuthService instanceAuthService, SignOnService signOnService, MfaService mfaService) {
		this.instanceAuthService = instanceAuthService;
		this.signOnService = signOnService;
		this.mfaService = mfaService;
	}

	@GetMapping("/sign-on")
	public SignOnResponse signOn(@RequestParam(name = "instance", required = false) String instance) {
		return signOnService.lookup(instance);
	}

	@PostMapping("/sign-on/return")
	public CurrentUserResponse signOnReturn(
			@RequestBody SignOnReturnRequest request,
			HttpServletRequest httpRequest,
			HttpServletResponse httpResponse
	) {
		return instanceAuthService.acceptProof(request, httpRequest, httpResponse);
	}

	@PostMapping("/login")
	public CurrentUserResponse login(
			@Valid @RequestBody InstanceLoginRequest request,
			HttpServletRequest httpRequest,
			HttpServletResponse httpResponse
	) {
		return instanceAuthService.login(request, httpRequest, httpResponse);
	}

	@PutMapping("/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void password(Authentication authentication, @RequestBody ChangePasswordRequest request) {
		if (!(authentication.getPrincipal() instanceof PlatformPrincipal principal)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
		}
		instanceAuthService.changePassword(principal, request);
	}

	@GetMapping("/me")
	public CurrentUserResponse me(Authentication authentication) {
		if (!(authentication.getPrincipal() instanceof PlatformPrincipal principal)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
		}
		return CurrentUserResponse.from(principal);
	}

	@GetMapping("/mfa")
	public MfaStatusResponse mfaStatus(Authentication authentication) {
		return mfaService.status(principal(authentication));
	}

	@PostMapping("/mfa/setup")
	public MfaStatusResponse mfaSetup(Authentication authentication) {
		return mfaService.beginSetup(principal(authentication));
	}

	@PostMapping("/mfa/confirm")
	public MfaStatusResponse mfaConfirm(Authentication authentication, @RequestBody MfaCodeRequest request) {
		return mfaService.confirmSetup(principal(authentication), request);
	}

	@PostMapping("/mfa/disable")
	public MfaStatusResponse mfaDisable(Authentication authentication, @RequestBody MfaCodeRequest request) {
		return mfaService.disable(principal(authentication), request);
	}

	@PostMapping("/mfa/verify")
	public CurrentUserResponse mfaVerify(
			@RequestBody MfaCodeRequest request,
			HttpServletRequest httpRequest,
			HttpServletResponse httpResponse
	) {
		return mfaService.verifyLogin(request, httpRequest, httpResponse);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication != null && authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
