package com.platform.config;

import com.platform.directory.RoleRefreshInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class RoleRefreshConfig implements WebMvcConfigurer {

	private final RoleRefreshInterceptor roleRefreshInterceptor;

	public RoleRefreshConfig(RoleRefreshInterceptor roleRefreshInterceptor) {
		this.roleRefreshInterceptor = roleRefreshInterceptor;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(roleRefreshInterceptor).addPathPatterns("/api/**");
	}

}
