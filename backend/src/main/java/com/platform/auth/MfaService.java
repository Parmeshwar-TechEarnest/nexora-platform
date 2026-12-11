package com.platform.auth;

import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class MfaService {

	static final String PENDING_USER_ATTRIBUTE = "platform.mfa.pendingUserId";

	private final PlatformUserRepository users;
	private final InstanceAuthService instanceAuthService;

	public MfaService(PlatformUserRepository users, InstanceAuthService instanceAuthService) {
		this.users = users;
		this.instanceAuthService = instanceAuthService;
	}

	@Transactional(readOnly = true)
	public MfaStatusResponse status(PlatformPrincipal principal) {
		PlatformUser person = person(principal.getUserId());
		return new MfaStatusResponse(person.isMfaEnabled(), person.getMfaPendingSecret() != null, null, null);
	}

	@Transactional
	public MfaStatusResponse beginSetup(PlatformPrincipal principal) {
		PlatformUser person = person(principal.getUserId());
		if (person.isMfaEnabled()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Authenticator is already turned on");
		}
		String secret = Totp.newSecret();
		person.setMfaPendingSecret(secret);
		String account = person.getUsername() + "@" + person.getInstance().getSlug();
		return new MfaStatusResponse(false, true, secret, Totp.otpAuthUri("Platform", account, secret));
	}

	@Transactional
	public MfaStatusResponse confirmSetup(PlatformPrincipal principal, MfaCodeRequest request) {
		PlatformUser person = person(principal.getUserId());
		String pending = person.getMfaPendingSecret();
		if (pending == null || pending.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start authenticator setup first");
		}
		if (!Totp.verify(pending, request == null ? null : request.code())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That authenticator code is wrong");
		}
		person.setMfaSecret(pending);
		person.setMfaPendingSecret(null);
		person.setMfaEnabled(true);
		return new MfaStatusResponse(true, false, null, null);
	}

	@Transactional
	public MfaStatusResponse disable(PlatformPrincipal principal, MfaCodeRequest request) {
		PlatformUser person = person(principal.getUserId());
		if (!person.isMfaEnabled()) {
			return new MfaStatusResponse(false, false, null, null);
		}
		if (!Totp.verify(person.getMfaSecret(), request == null ? null : request.code())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That authenticator code is wrong");
		}
		person.setMfaEnabled(false);
		person.setMfaSecret(null);
		person.setMfaPendingSecret(null);
		return new MfaStatusResponse(false, false, null, null);
	}

	@Transactional
	public CurrentUserResponse verifyLogin(MfaCodeRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
		HttpSession session = httpRequest.getSession(false);
		if (session == null || session.getAttribute(PENDING_USER_ATTRIBUTE) == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in with your password first");
		}
		UUID userId;
		try {
			userId = UUID.fromString(String.valueOf(session.getAttribute(PENDING_USER_ATTRIBUTE)));
		} catch (IllegalArgumentException exception) {
			session.removeAttribute(PENDING_USER_ATTRIBUTE);
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in with your password first");
		}
		PlatformUser person = users.findById(userId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in with your password first"));
		if (!person.isMfaEnabled() || person.getMfaSecret() == null) {
			session.removeAttribute(PENDING_USER_ATTRIBUTE);
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Authenticator is not turned on for this person");
		}
		if (!Totp.verify(person.getMfaSecret(), request == null ? null : request.code())) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That authenticator code is wrong");
		}
		session.removeAttribute(PENDING_USER_ATTRIBUTE);
		return instanceAuthService.establish(person, httpRequest, httpResponse);
	}

	private PlatformUser person(UUID userId) {
		return users.findById(userId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required"));
	}

}
