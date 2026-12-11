package com.platform.observability;

import com.platform.auth.PlatformPrincipal;
import com.platform.operator.OperatorPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

public class StructuredRequestLogFilter extends OncePerRequestFilter {

	private static final Logger REQUEST_LOG = LoggerFactory.getLogger("platform.request");

	private final RequestMetrics metrics;

	public StructuredRequestLogFilter(RequestMetrics metrics) {
		this.metrics = metrics;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI();
		return path == null || !path.startsWith("/api/") || "/api/health".equals(path);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String traceId = UUID.randomUUID().toString();
		request.setAttribute("platform.trace_id", traceId);
		response.setHeader("X-Request-Id", traceId);
		long started = System.nanoTime();
		try {
			chain.doFilter(request, response);
		} finally {
			int status = response.getStatus();
			long durationMs = (System.nanoTime() - started) / 1_000_000L;
			String tenantId = "";
			String userId = "";
			Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
			if (authentication != null && authentication.getPrincipal() instanceof PlatformPrincipal principal) {
				tenantId = principal.getInstanceId() == null ? "" : principal.getInstanceId().toString();
				userId = principal.getUserId() == null ? "" : principal.getUserId().toString();
			} else if (authentication != null && authentication.getPrincipal() instanceof OperatorPrincipal) {
				tenantId = "operator";
				userId = "operator";
			}
			metrics.record(status, durationMs);
			REQUEST_LOG.info(
					"{\"type\":\"request\",\"trace_id\":\"" + json(traceId)
							+ "\",\"tenant_id\":\"" + json(tenantId)
							+ "\",\"user_id\":\"" + json(userId)
							+ "\",\"method\":\"" + json(request.getMethod())
							+ "\",\"path\":\"" + json(pathOf(request))
							+ "\",\"status\":" + status
							+ ",\"duration_ms\":" + durationMs
							+ "}"
			);
		}
	}

	private static String pathOf(HttpServletRequest request) {
		String uri = request.getRequestURI();
		return uri == null ? "" : uri;
	}

	private static String json(String value) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		return value
				.replace("\\", "\\\\")
				.replace("\"", "\\\"")
				.replace("\r", "\\r")
				.replace("\n", "\\n");
	}

}
