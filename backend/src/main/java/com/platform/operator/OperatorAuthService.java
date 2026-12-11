package com.platform.operator;

import com.platform.auth.LoginRequest;
import com.platform.domain.OperatorUser;
import com.platform.domain.OperatorUserRepository;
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
import org.springframework.web.server.ResponseStatusException;

@Service
public class OperatorAuthService {

	private final OperatorUserRepository operatorRepository;
	private final PasswordEncoder passwordEncoder;
	private final SecurityContextRepository securityContextRepository;

	public OperatorAuthService(
			OperatorUserRepository operatorRepository,
			PasswordEncoder passwordEncoder,
			SecurityContextRepository securityContextRepository
	) {
		this.operatorRepository = operatorRepository;
		this.passwordEncoder = passwordEncoder;
		this.securityContextRepository = securityContextRepository;
	}

	public OperatorSession login(LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
		OperatorUser user = operatorRepository.findByUsername(request.username().trim())
				.filter(found -> passwordEncoder.matches(request.password(), found.getPasswordHash()))
				.orElseThrow(() -> new BadCredentialsException("Invalid username or password"));
		OperatorPrincipal principal = new OperatorPrincipal(user);
		UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
				principal,
				null,
				principal.getAuthorities()
		);
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		SecurityContextHolder.setContext(context);
		securityContextRepository.saveContext(context, httpRequest, httpResponse);
		return new OperatorSession(principal.getUsername(), principal.getDisplayName());
	}

	public OperatorSession current() {
		Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
		if (principal instanceof OperatorPrincipal operator) {
			return new OperatorSession(operator.getUsername(), operator.getDisplayName());
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
