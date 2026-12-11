package com.platform.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;

public class RequestLimitFilter extends OncePerRequestFilter {

	private final RequestLimitService requestLimitService;

	public RequestLimitFilter(RequestLimitService requestLimitService) {
		this.requestLimitService = requestLimitService;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if ("/api/health".equals(request.getRequestURI())) {
			chain.doFilter(request, response);
			return;
		}
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			String message = requestLimitService.consume(principal.getInstanceId(), Instant.now());
			if (message != null) {
				response.setStatus(429);
				response.setContentType("application/json");
				response.getWriter().write("{\"message\":\"" + message + "\"}");
				return;
			}
		}
		chain.doFilter(request, response);
	}

}
