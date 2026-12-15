package com.platform.auth;

public record CurrentUserResponse(
		String id,
		String username,
		String displayName,
		String role,
		java.util.List<String> roles,
		InstanceResponse instance
) {

	public record InstanceResponse(String name, String slug) {
	}

	public static CurrentUserResponse from(PlatformPrincipal principal) {
		return new CurrentUserResponse(
				principal.getUserId().toString(),
				principal.getUsername(),
				principal.getDisplayName(),
				principal.getRole(),
				principal.getRoles().stream().toList(),
				new InstanceResponse(principal.getInstanceName(), principal.getInstanceSlug())
		);
	}

}
