package com.platform.auth;

import com.platform.domain.PlatformUser;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class PlatformPrincipal implements UserDetails, Serializable {

	@Serial
	private static final long serialVersionUID = 1L;

	private final UUID userId;
	private final String username;
	private final String passwordHash;
	private final String displayName;
	private final String role;
	private final Set<String> roles;
	private final boolean active;
	private final UUID instanceId;
	private final String instanceName;
	private final String instanceSlug;

	public PlatformPrincipal(PlatformUser user, Set<String> roles) {
		this.userId = user.getId();
		this.username = user.getUsername();
		this.passwordHash = user.getPasswordHash();
		this.displayName = user.getDisplayName();
		this.roles = new LinkedHashSet<>(roles);
		this.role = primary(this.roles, user.getRole());
		this.active = user.isActive();
		this.instanceId = user.getInstance().getId();
		this.instanceName = user.getInstance().getName();
		this.instanceSlug = user.getInstance().getSlug();
	}

	private static String primary(Set<String> roles, String stored) {
		if (roles.contains("ADMIN")) {
			return "ADMIN";
		}
		if (roles.contains("HR_AGENT")) {
			return "HR_AGENT";
		}
		if (roles.contains("EMPLOYEE")) {
			return "EMPLOYEE";
		}
		return stored;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getDisplayName() {
		return displayName;
	}

	public String getRole() {
		return role;
	}

	public Set<String> getRoles() {
		return roles;
	}

	public boolean isActive() {
		return active;
	}

	public UUID getInstanceId() {
		return instanceId;
	}

	public String getInstanceName() {
		return instanceName;
	}

	public String getInstanceSlug() {
		return instanceSlug;
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return roles.stream().map(roleCode -> new SimpleGrantedAuthority("ROLE_" + roleCode)).toList();
	}

	@Override
	public String getPassword() {
		return passwordHash;
	}

	@Override
	public String getUsername() {
		return username;
	}

}
