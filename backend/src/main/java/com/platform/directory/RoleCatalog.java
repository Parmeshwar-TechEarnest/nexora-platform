package com.platform.directory;

import com.platform.domain.CustomerInstance;
import com.platform.domain.PlatformUser;
import com.platform.domain.RoleDefinition;
import com.platform.domain.RoleDefinitionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class RoleCatalog {

	public static final Map<String, String> STANDARD = new LinkedHashMap<>();

	static {
		STANDARD.put("ADMIN", "Admin");
		STANDARD.put("EMPLOYEE", "Employee");
		STANDARD.put("HR_AGENT", "HR agent");
	}

	private final RoleDefinitionRepository roleRepository;

	public RoleCatalog(RoleDefinitionRepository roleRepository) {
		this.roleRepository = roleRepository;
	}

	@Transactional
	public void ensure(CustomerInstance instance) {
		for (Map.Entry<String, String> standard : STANDARD.entrySet()) {
			if (roleRepository.findByInstanceIdAndCode(instance.getId(), standard.getKey()).isEmpty()) {
				RoleDefinition role = new RoleDefinition();
				role.setId(UUID.randomUUID());
				role.setInstance(instance);
				role.setCode(standard.getKey());
				role.setName(standard.getValue());
				roleRepository.save(role);
			}
		}
	}

	@Transactional
	public void grant(PlatformUser person, String code) {
		RoleDefinition role = require(person.getInstance().getId(), code);
		person.getRoles().add(role);
		if ("ADMIN".equals(code)) {
			person.setRole("ADMIN");
		} else if (!"ADMIN".equals(person.getRole())) {
			person.setRole("EMPLOYEE");
		}
	}

	@Transactional
	public RoleDefinition define(CustomerInstance instance, String code, String name) {
		String normalized = normalize(code);
		return roleRepository.findByInstanceIdAndCode(instance.getId(), normalized)
				.orElseGet(() -> {
					RoleDefinition role = new RoleDefinition();
					role.setId(UUID.randomUUID());
					role.setInstance(instance);
					role.setCode(normalized);
					role.setName(name.trim());
					return roleRepository.save(role);
				});
	}

	@Transactional(readOnly = true)
	public RoleDefinition require(UUID instanceId, String code) {
		String normalized = normalize(code);
		return roleRepository.findByInstanceIdAndCode(instanceId, normalized)
				.orElseThrow(() -> new ResponseStatusException(
						HttpStatus.BAD_REQUEST,
						STANDARD.containsKey(normalized) ? "Roles are not ready for this instance" : "Unknown role"
				));
	}

	private String normalize(String code) {
		String normalized = code == null ? "" : code.trim().toUpperCase();
		if (!normalized.matches("[A-Z][A-Z0-9_]{1,39}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role");
		}
		return normalized;
	}

}
