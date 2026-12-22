package com.platform.security;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.ImpersonationAudit;
import com.platform.domain.ImpersonationAuditRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.domain.RoleInheritance;
import com.platform.domain.RoleInheritanceRepository;
import com.platform.domain.TempPermission;
import com.platform.domain.TempPermissionRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/security/depth")
public class SecurityDepthController {

	private final RoleInheritanceRepository roleInheritances;
	private final ImpersonationAuditRepository impersonationAudits;
	private final TempPermissionRepository tempPermissions;
	private final PlatformUserRepository users;

	public SecurityDepthController(
			RoleInheritanceRepository roleInheritances,
			ImpersonationAuditRepository impersonationAudits,
			TempPermissionRepository tempPermissions,
			PlatformUserRepository users
	) {
		this.roleInheritances = roleInheritances;
		this.impersonationAudits = impersonationAudits;
		this.tempPermissions = tempPermissions;
		this.users = users;
	}

	@GetMapping("/roles")
	public List<RoleInheritance> listRoles(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		return roleInheritances.findByInstanceIdOrderByParentRoleAsc(principal.getInstanceId());
	}

	@PostMapping("/roles")
	public RoleInheritance addRoleInheritance(
			Authentication authentication,
			@Valid @RequestBody RoleInheritanceRequest request
	) {
		PlatformPrincipal principal = requireAdmin(authentication);
		RoleInheritance entity = new RoleInheritance();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setParentRole(request.parentRole().trim().toUpperCase());
		entity.setChildRole(request.childRole().trim().toUpperCase());
		entity.setCreatedAt(Instant.now());
		return roleInheritances.save(entity);
	}

	@GetMapping("/impersonations")
	public List<ImpersonationAudit> listImpersonations(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		return impersonationAudits.findTop50ByInstanceIdOrderByStartedAtDesc(principal.getInstanceId());
	}

	@PostMapping("/impersonate")
	public ImpersonationAudit recordImpersonation(
			Authentication authentication,
			@Valid @RequestBody ImpersonateRequest request
	) {
		PlatformPrincipal principal = requireAdmin(authentication);
		PlatformUser target = users.findById(request.targetUserId())
				.filter(u -> u.getInstance().getId().equals(principal.getInstanceId()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Target user not found"));
		ImpersonationAudit audit = new ImpersonationAudit();
		audit.setId(UUID.randomUUID());
		audit.setInstanceId(principal.getInstanceId());
		audit.setAdminUserId(principal.getUserId());
		audit.setAdminUsername(principal.getUsername());
		audit.setTargetUserId(target.getId());
		audit.setTargetUsername(target.getUsername());
		audit.setStartedAt(Instant.now());
		return impersonationAudits.save(audit);
	}

	@GetMapping("/temp-permissions")
	public List<TempPermission> listTempPermissions(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		return tempPermissions.findByInstanceIdOrderByExpiresAtDesc(principal.getInstanceId());
	}

	@PostMapping("/temp-permissions")
	public TempPermission grantTempPermission(
			Authentication authentication,
			@Valid @RequestBody TempPermissionRequest request
	) {
		PlatformPrincipal principal = requireAdmin(authentication);
		int minutes = request.durationMinutes() <= 0 ? 60 : request.durationMinutes();
		TempPermission entity = new TempPermission();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setUserId(request.userId());
		entity.setRoleName(request.roleName().trim().toUpperCase());
		entity.setTableId(request.tableId());
		entity.setExpiresAt(Instant.now().plus(minutes, ChronoUnit.MINUTES));
		entity.setGrantedBy(principal.getUserId());
		entity.setCreatedAt(Instant.now());
		return tempPermissions.save(entity);
	}

	@PostMapping("/debug")
	public AccessDebugResponse debugAccess(
			Authentication authentication,
			@Valid @RequestBody AccessDebugRequest request
	) {
		PlatformPrincipal principal = requireAdmin(authentication);
		PlatformUser target = users.findById(request.userId())
				.filter(u -> u.getInstance().getId().equals(principal.getInstanceId()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

		Set<String> effectiveRoles = new LinkedHashSet<>();
		effectiveRoles.add(target.getRole());

		List<RoleInheritance> edges = roleInheritances.findByInstanceIdOrderByParentRoleAsc(principal.getInstanceId());
		boolean changed = true;
		while (changed) {
			changed = false;
			for (RoleInheritance edge : edges) {
				if (effectiveRoles.contains(edge.getParentRole()) && effectiveRoles.add(edge.getChildRole())) {
					changed = true;
				}
			}
		}

		Instant now = Instant.now();
		List<String> tempGrants = new ArrayList<>();
		for (TempPermission tp : tempPermissions.findByInstanceIdOrderByExpiresAtDesc(principal.getInstanceId())) {
			if (tp.getUserId().equals(target.getId()) && tp.getExpiresAt().isAfter(now)) {
				effectiveRoles.add(tp.getRoleName());
				tempGrants.add(tp.getRoleName() + " (expires " + tp.getExpiresAt() + ")");
			}
		}

		boolean allowed = effectiveRoles.contains("ADMIN") || !"DELETE".equalsIgnoreCase(request.operation());
		List<String> reasons = new ArrayList<>();
		reasons.add("Base role: " + target.getRole());
		reasons.add("Effective roles (with inheritance): " + String.join(", ", effectiveRoles));
		if (!tempGrants.isEmpty()) {
			reasons.add("Active temporary permissions: " + String.join(", ", tempGrants));
		}
		reasons.add(allowed
				? "Allowed for " + request.operation().toUpperCase() + " on " + request.tableName()
				: "Denied: " + request.operation().toUpperCase() + " requires ADMIN");

		return new AccessDebugResponse(target.getUsername(), allowed, List.copyOf(effectiveRoles), reasons);
	}

	private PlatformPrincipal requireAdmin(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal
				&& "ADMIN".equalsIgnoreCase(platformPrincipal.getRole())) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
	}

	public record RoleInheritanceRequest(@NotBlank String parentRole, @NotBlank String childRole) {}
	public record ImpersonateRequest(@NotNull UUID targetUserId) {}
	public record TempPermissionRequest(@NotNull UUID userId, @NotBlank String roleName, UUID tableId, int durationMinutes) {}
	public record AccessDebugRequest(@NotNull UUID userId, @NotBlank String tableName, @NotBlank String operation) {}
	public record AccessDebugResponse(String username, boolean allowed, List<String> effectiveRoles, List<String> reasons) {}
}
