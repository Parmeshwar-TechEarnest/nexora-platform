package com.platform.auth;

import com.platform.directory.EffectiveRoleService;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

@Service
public class InstanceAuthService {

	private final CustomerInstanceRepository instanceRepository;
	private final PlatformUserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final EffectiveRoleService roleService;
	private final SecurityContextRepository securityContextRepository;
	private final SignOnService signOnService;

	public InstanceAuthService(
			CustomerInstanceRepository instanceRepository,
			PlatformUserRepository userRepository,
			PasswordEncoder passwordEncoder,
			EffectiveRoleService roleService,
			SecurityContextRepository securityContextRepository,
			SignOnService signOnService
	) {
		this.instanceRepository = instanceRepository;
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.roleService = roleService;
		this.securityContextRepository = securityContextRepository;
		this.signOnService = signOnService;
	}

	@Transactional(readOnly = true)
	public CurrentUserResponse login(InstanceLoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
		CustomerInstance instance = instanceRepository.findBySlug(request.instanceSlug().trim())
				.orElseThrow(() -> new BadCredentialsException("Invalid username or password"));
		PlatformUser person = userRepository.findByInstanceIdAndUsername(instance.getId(), request.username().trim())
				.filter(found -> passwordEncoder.matches(request.password(), found.getPasswordHash()))
				.orElseThrow(() -> new BadCredentialsException("Invalid username or password"));
		if (!person.isActive()) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is inactive");
		}
		if (person.isMfaEnabled() && person.getMfaSecret() != null && !person.getMfaSecret().isBlank()) {
			httpRequest.getSession(true).setAttribute(MfaService.PENDING_USER_ATTRIBUTE, person.getId().toString());
			throw new MfaRequiredException();
		}
		return establish(person, httpRequest, httpResponse);
	}

	@Transactional
	public void changePassword(PlatformPrincipal principal, ChangePasswordRequest request) {
		PlatformUser person = userRepository.findById(principal.getUserId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required"));
		String current = request == null || request.currentPassword() == null ? "" : request.currentPassword();
		String next = request == null || request.newPassword() == null ? "" : request.newPassword();
		if (!passwordEncoder.matches(current, person.getPasswordHash())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The current password is wrong");
		}
		if (next.length() < 8 || next.length() > 100) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a password of at least 8 characters");
		}
		if (next.equals(current)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a different password");
		}
		person.setPasswordHash(passwordEncoder.encode(next));
	}

	@Transactional(readOnly = true)
	public CurrentUserResponse acceptProof(SignOnReturnRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
		return establish(signOnService.verify(request), httpRequest, httpResponse);
	}

	CurrentUserResponse establish(PlatformUser person, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
		Set<String> roles = roleService.codes(person);
		guardPeopleLimit(person, roles);
		PlatformPrincipal principal = new PlatformPrincipal(person, roles);
		UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
				principal,
				null,
				principal.getAuthorities()
		);
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		SecurityContextHolder.setContext(context);
		securityContextRepository.saveContext(context, httpRequest, httpResponse);
		return CurrentUserResponse.from(principal);
	}

	private void guardPeopleLimit(PlatformUser person, Set<String> roles) {
		CustomerInstance instance = person.getInstance();
		Integer limit = instance.getPeopleLimit();
		if (limit == null) {
			return;
		}
		if (roles.contains("ADMIN") || "ADMIN".equals(person.getRole())) {
			return;
		}
		long count = userRepository.countByInstanceId(instance.getId());
		if (count > limit) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This company is over its people limit");
		}
	}

}
