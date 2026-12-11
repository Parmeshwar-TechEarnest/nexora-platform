package com.platform.directory;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/directory")
public class DirectoryController {

	private final DirectoryService directoryService;

	public DirectoryController(DirectoryService directoryService) {
		this.directoryService = directoryService;
	}

	@GetMapping("/people")
	public List<PersonResponse> people(Authentication authentication) {
		return directoryService.people(principal(authentication));
	}

	@GetMapping("/people-count")
	public PeopleCountResponse peopleCount(Authentication authentication) {
		return directoryService.peopleCount(principal(authentication));
	}

	@PostMapping("/people")
	public PersonResponse createPerson(Authentication authentication, @Valid @RequestBody SavePersonRequest request) {
		return directoryService.createPerson(principal(authentication), request);
	}

	@PutMapping("/people/{personId}")
	public PersonResponse updatePerson(
			Authentication authentication,
			@PathVariable UUID personId,
			@Valid @RequestBody SavePersonRequest request
	) {
		return directoryService.updatePerson(principal(authentication), personId, request);
	}

	@GetMapping("/groups")
	public List<GroupDetailResponse> groups(Authentication authentication) {
		return directoryService.groups(principal(authentication));
	}

	@PostMapping("/groups")
	public GroupDetailResponse createGroup(Authentication authentication, @Valid @RequestBody CreateGroupRequest request) {
		return directoryService.createGroup(principal(authentication), request);
	}

	@PutMapping("/groups/{groupId}")
	public GroupDetailResponse updateGroup(
			Authentication authentication,
			@PathVariable UUID groupId,
			@RequestBody UpdateGroupRequest request
	) {
		return directoryService.updateGroup(principal(authentication), groupId, request);
	}

	@GetMapping("/roles")
	public List<RoleResponse> roles(Authentication authentication) {
		return directoryService.roles(principal(authentication));
	}

	@GetMapping("/assignees")
	public List<AssigneeResponse> assignees(Authentication authentication) {
		return directoryService.assignees(principal(authentication));
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
