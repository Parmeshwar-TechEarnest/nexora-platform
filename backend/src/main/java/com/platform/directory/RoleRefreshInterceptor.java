package com.platform.directory;

import com.platform.auth.PlatformPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RoleRefreshInterceptor implements HandlerInterceptor {

	private final EffectiveRoleService roleService;

	public RoleRefreshInterceptor(EffectiveRoleService roleService) {
		this.roleService = roleService;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof PlatformPrincipal current)) {
			return true;
		}
		if (request.getRequestURI().startsWith("/api/auth/login")) {
			return true;
		}
		PlatformPrincipal fresh = roleService.load(current.getUserId());
		if (!fresh.isActive()) {
			SecurityContextHolder.clearContext();
			response.setStatus(HttpStatus.FORBIDDEN.value());
			response.setContentType("application/json");
			response.getWriter().write("{\"message\":\"This account is inactive\"}");
			return false;
		}
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(fresh, null, fresh.getAuthorities())
		);
		return true;
	}

}
