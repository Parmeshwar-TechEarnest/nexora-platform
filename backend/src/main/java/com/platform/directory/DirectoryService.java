package com.platform.directory;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.domain.RoleDefinition;
import com.platform.domain.RoleDefinitionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class DirectoryService {

	private final CustomerInstanceRepository instanceRepository;
	private final PlatformUserRepository userRepository;
	private final PlatformGroupRepository groupRepository;
	private final RoleDefinitionRepository roleRepository;
	private final RoleCatalog roleCatalog;
	private final PasswordEncoder passwordEncoder;

	public DirectoryService(
			CustomerInstanceRepository instanceRepository,
			PlatformUserRepository userRepository,
			PlatformGroupRepository groupRepository,
			RoleDefinitionRepository roleRepository,
			RoleCatalog roleCatalog,
			PasswordEncoder passwordEncoder
	) {
		this.instanceRepository = instanceRepository;
		this.userRepository = userRepository;
		this.groupRepository = groupRepository;
		this.roleRepository = roleRepository;
		this.roleCatalog = roleCatalog;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional(readOnly = true)
	public List<PersonResponse> people(PlatformPrincipal principal) {
		requireAdmin(principal);
		return userRepository.findByInstanceIdOrderByDisplayNameAsc(principal.getInstanceId()).stream()
				.map(this::person)
				.toList();
	}

	@Transactional(readOnly = true)
	public PeopleCountResponse peopleCount(PlatformPrincipal principal) {
		requireAdmin(principal);
		CustomerInstance instance = instance(principal);
		return new PeopleCountResponse(instance.getPeopleLimit(), userRepository.countByInstanceId(instance.getId()));
	}

	@Transactional(readOnly = true)
	public List<AssigneeResponse> assignees(PlatformPrincipal principal) {
		return userRepository.findByInstanceIdOrderByDisplayNameAsc(principal.getInstanceId()).stream()
				.filter(PlatformUser::isActive)
				.map(user -> new AssigneeResponse(user.getId(), user.getDisplayName(), user.getUsername()))
				.toList();
	}

	@Transactional
	public PersonResponse createPerson(PlatformPrincipal principal, SavePersonRequest request) {
		requireAdmin(principal);
		if (request.password() == null || request.password().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a password of at least 8 characters");
		}
		String username = request.username().trim();
		if (userRepository.existsByInstanceIdAndUsername(principal.getInstanceId(), username)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That username is already used in this instance");
		}
		CustomerInstance instance = instance(principal);
		Integer limit = instance.getPeopleLimit();
		if (limit != null && userRepository.countByInstanceId(instance.getId()) >= limit) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This company can have " + limit + " people");
		}
		roleCatalog.ensure(instance);
		PlatformUser person = new PlatformUser();
		person.setId(UUID.randomUUID());
		person.setInstance(instance);
		person.setUsername(username);
		person.setPasswordHash(passwordEncoder.encode(request.password()));
		person.setCreatedAt(Instant.now());
		person.setRole("EMPLOYEE");
		apply(person, request, principal);
		userRepository.save(person);
		return person(person);
	}

	@Transactional
	public PersonResponse updatePerson(PlatformPrincipal principal, UUID personId, SavePersonRequest request) {
		requireAdmin(principal);
		PlatformUser person = personInInstance(principal, personId);
		String username = request.username().trim();
		userRepository.findByInstanceIdAndUsername(principal.getInstanceId(), username)
				.filter(found -> !found.getId().equals(person.getId()))
				.ifPresent(found -> {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That username is already used in this instance");
				});
		person.setUsername(username);
		if (request.password() != null && !request.password().isBlank()) {
			person.setPasswordHash(passwordEncoder.encode(request.password()));
		}
		apply(person, request, principal);
		return person(person);
	}

	@Transactional(readOnly = true)
	public List<GroupDetailResponse> groups(PlatformPrincipal principal) {
		requireAdmin(principal);
		return groupRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(this::group)
				.toList();
	}

	@Transactional
	public GroupDetailResponse createGroup(PlatformPrincipal principal, CreateGroupRequest request) {
		requireAdmin(principal);
		String name = request.name().trim();
		if (groupRepository.findByInstanceIdAndNameIgnoreCase(principal.getInstanceId(), name).isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That group already exists");
		}
		PlatformGroup group = new PlatformGroup();
		group.setId(UUID.randomUUID());
		group.setInstance(instance(principal));
		group.setName(name);
		group.setCreatedAt(Instant.now());
		groupRepository.save(group);
		return group(group);
	}

	@Transactional
	public GroupDetailResponse updateGroup(PlatformPrincipal principal, UUID groupId, UpdateGroupRequest request) {
		requireAdmin(principal);
		PlatformGroup group = groupRepository.findWithInstance(groupId)
				.filter(found -> found.getInstance().getId().equals(principal.getInstanceId()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));
		roleCatalog.ensure(group.getInstance());
		Set<PlatformUser> members = new HashSet<>();
		for (String username : request.members() == null ? List.<String>of() : request.members()) {
			members.add(personInInstance(principal, username));
		}
		group.getMembers().clear();
		group.getMembers().addAll(members);
		group.getRoles().clear();
		for (String code : request.roles() == null ? List.<String>of() : request.roles()) {
			group.getRoles().add(roleCatalog.require(principal.getInstanceId(), code));
		}
		return group(group);
	}

	@Transactional(readOnly = true)
	public List<RoleResponse> roles(PlatformPrincipal principal) {
		requireAdmin(principal);
		return roleRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(role -> new RoleResponse(role.getCode(), role.getName()))
				.toList();
	}

	private void apply(PlatformUser person, SavePersonRequest request, PlatformPrincipal principal) {
		person.setDisplayName(request.displayName().trim());
		person.setEmail(request.email().trim());
		person.setActive(request.active());
		if (request.managerId() == null) {
			person.setManager(null);
		} else {
			PlatformUser manager = personInInstance(principal, request.managerId());
			if (manager.getId().equals(person.getId())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A person cannot be their own manager");
			}
			person.setManager(manager);
		}
		person.getRoles().clear();
		boolean admin = false;
		for (String code : request.roles()) {
			RoleDefinition role = roleCatalog.require(principal.getInstanceId(), code);
			person.getRoles().add(role);
			admin = admin || "ADMIN".equals(role.getCode());
		}
		person.setRole(admin ? "ADMIN" : "EMPLOYEE");
	}

	private PersonResponse person(PlatformUser person) {
		List<String> roles = person.getRoles().stream().map(RoleDefinition::getCode).sorted().toList();
		List<String> groups = groupRepository.findByInstanceIdOrderByNameAsc(person.getInstance().getId()).stream()
				.filter(group -> group.getMembers().stream().anyMatch(member -> member.getId().equals(person.getId())))
				.map(PlatformGroup::getName)
				.sorted()
				.toList();
		PlatformUser manager = person.getManager();
		return new PersonResponse(
				person.getId(),
				person.getUsername(),
				person.getDisplayName(),
				person.getEmail(),
				person.isActive(),
				manager == null ? null : manager.getId(),
				manager == null ? null : manager.getDisplayName(),
				roles,
				groups
		);
	}

	private GroupDetailResponse group(PlatformGroup group) {
		List<String> members = group.getMembers().stream()
				.map(PlatformUser::getUsername)
				.sorted(Comparator.naturalOrder())
				.toList();
		List<String> roles = group.getRoles().stream().map(RoleDefinition::getCode).sorted().toList();
		return new GroupDetailResponse(group.getId(), group.getName(), members, roles);
	}

	private PlatformUser personInInstance(PlatformPrincipal principal, UUID personId) {
		return userRepository.findById(personId)
				.filter(person -> person.getInstance().getId().equals(principal.getInstanceId()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Person not found"));
	}

	private PlatformUser personInInstance(PlatformPrincipal principal, String username) {
		return userRepository.findByInstanceIdAndUsername(principal.getInstanceId(), username.trim())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose people from this instance"));
	}

	private CustomerInstance instance(PlatformPrincipal principal) {
		return instanceRepository.findById(principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can manage people and groups");
		}
	}

}
