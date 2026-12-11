package com.platform.directory;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.PlatformGroupRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.domain.RoleDefinition;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class EffectiveRoleService {

	private final PlatformUserRepository userRepository;
	private final PlatformGroupRepository groupRepository;

	public EffectiveRoleService(PlatformUserRepository userRepository, PlatformGroupRepository groupRepository) {
		this.userRepository = userRepository;
		this.groupRepository = groupRepository;
	}

	@Transactional(readOnly = true)
	public PlatformPrincipal load(UUID userId) {
		PlatformUser person = userRepository.findById(userId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required"));
		return new PlatformPrincipal(person, codes(person));
	}

	@Transactional(readOnly = true)
	public Set<String> codes(PlatformUser person) {
		Set<String> codes = new LinkedHashSet<>();
		for (RoleDefinition role : person.getRoles()) {
			codes.add(role.getCode());
		}
		codes.addAll(groupRepository.findRoleCodesForMember(person.getId()));
		if (codes.isEmpty()) {
			codes.add("ADMIN".equals(person.getRole()) ? "ADMIN" : "EMPLOYEE");
		}
		return codes;
	}

}
