package com.platform.config;

import com.platform.apikeys.ApiKeyAuthenticationFilter;
import com.platform.apikeys.ApiKeyService;
import com.platform.auth.RequestLimitFilter;
import com.platform.auth.RequestLimitService;
import com.platform.observability.RequestMetrics;
import com.platform.observability.StructuredRequestLogFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
public class SecurityConfig {

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
		return configuration.getAuthenticationManager();
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	RequestLimitFilter requestLimitFilter(RequestLimitService requestLimitService) {
		return new RequestLimitFilter(requestLimitService);
	}

	@Bean
	FilterRegistrationBean<RequestLimitFilter> requestLimitFilterRegistration(RequestLimitFilter requestLimitFilter) {
		FilterRegistrationBean<RequestLimitFilter> registration = new FilterRegistrationBean<>(requestLimitFilter);
		registration.setEnabled(false);
		return registration;
	}

	@Bean
	ApiKeyAuthenticationFilter apiKeyAuthenticationFilter(ApiKeyService apiKeyService) {
		return new ApiKeyAuthenticationFilter(apiKeyService);
	}

	@Bean
	FilterRegistrationBean<ApiKeyAuthenticationFilter> apiKeyAuthenticationFilterRegistration(
			ApiKeyAuthenticationFilter apiKeyAuthenticationFilter
	) {
		FilterRegistrationBean<ApiKeyAuthenticationFilter> registration = new FilterRegistrationBean<>(apiKeyAuthenticationFilter);
		registration.setEnabled(false);
		return registration;
	}

	@Bean
	StructuredRequestLogFilter structuredRequestLogFilter(RequestMetrics metrics) {
		return new StructuredRequestLogFilter(metrics);
	}

	@Bean
	FilterRegistrationBean<StructuredRequestLogFilter> structuredRequestLogFilterRegistration(
			StructuredRequestLogFilter structuredRequestLogFilter
	) {
		FilterRegistrationBean<StructuredRequestLogFilter> registration = new FilterRegistrationBean<>(structuredRequestLogFilter);
		registration.addUrlPatterns("/api/*");
		registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
		return registration;
	}

	@Bean
	SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			RequestLimitFilter requestLimitFilter,
			ApiKeyAuthenticationFilter apiKeyAuthenticationFilter
	) throws Exception {
		http
				.addFilterBefore(apiKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
				.addFilterAfter(requestLimitFilter, AuthorizationFilter.class)
				.csrf(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/sign-on/return", "/api/auth/mfa/verify", "/api/operator/login").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/health", "/api/auth/sign-on", "/api/branding").permitAll()
						.anyRequest().authenticated())
				.logout(logout -> logout
						.logoutUrl("/api/auth/logout")
						.logoutSuccessHandler((request, response, authentication) ->
								response.setStatus(HttpServletResponse.SC_NO_CONTENT))
						.invalidateHttpSession(true))
				.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(
						(request, response, authException) -> {
							response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
							response.setContentType("application/json");
							response.getWriter().write("{\"message\":\"Authentication required\"}");
						}));
		return http.build();
	}

}
