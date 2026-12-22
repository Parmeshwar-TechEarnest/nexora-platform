package com.platform.security;

import com.platform.domain.PlatformRole;
import com.platform.domain.PlatformRoleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/roles")
public class RoleController {

	private final PlatformRoleRepository roles;

	public RoleController(PlatformRoleRepository roles) {
		this.roles = roles;
	}

	@GetMapping
	public List<PlatformRole> list() {
		return roles.findAllByOrderByNameAsc();
	}

	@PostMapping
	public PlatformRole create(@Valid @RequestBody CreateRoleRequest request) {
		PlatformRole role = new PlatformRole();
		role.setId(UUID.randomUUID());
		role.setName(request.name().trim().toUpperCase());
		role.setDescription(request.description() == null ? "" : request.description().trim());
		role.setScope(request.scope() == null || request.scope().isBlank() ? "APPLICATION" : request.scope().trim().toUpperCase());
		role.setCreatedAt(Instant.now());
		return roles.save(role);
	}

	public record CreateRoleRequest(@NotBlank String name, String description, String scope) {}
}
