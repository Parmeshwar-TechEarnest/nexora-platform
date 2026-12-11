package com.platform.apikeys;

import com.platform.auth.PlatformPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

	private final ApiKeyService apiKeyService;

	public ApiKeyAuthenticationFilter(ApiKeyService apiKeyService) {
		this.apiKeyService = apiKeyService;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		String header = request.getHeader(ApiKeyService.HEADER);
		if (header == null || header.isBlank()) {
			filterChain.doFilter(request, response);
			return;
		}
		Optional<PlatformPrincipal> principal = apiKeyService.authenticate(header);
		if (principal.isEmpty()) {
			SecurityContextHolder.clearContext();
			response.setStatus(HttpStatus.UNAUTHORIZED.value());
			response.setContentType("application/json");
			response.getWriter().write("{\"message\":\"Invalid API key\"}");
			return;
		}
		PlatformPrincipal person = principal.get();
		UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
				person,
				null,
				person.getAuthorities()
		);
		SecurityContextHolder.getContext().setAuthentication(authentication);
		filterChain.doFilter(request, response);
	}

}
