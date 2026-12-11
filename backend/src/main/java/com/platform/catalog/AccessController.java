package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.AccessOperation;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/tables/{tableId}")
public class AccessController {

	private final CatalogService catalogService;
	private final AccessService accessService;

	public AccessController(CatalogService catalogService, AccessService accessService) {
		this.catalogService = catalogService;
		this.accessService = accessService;
	}

	@GetMapping("/access-rules")
	public List<AccessRuleResponse> list(Authentication authentication, @PathVariable UUID tableId) {
		DataTable table = owned(authentication, tableId);
		return accessService.list(table);
	}

	@PostMapping("/access-rules")
	public AccessRuleResponse add(
			Authentication authentication,
			@PathVariable UUID tableId,
			@Valid @RequestBody SaveAccessRuleRequest request
	) {
		DataTable table = owned(authentication, tableId);
		Set<String> fields = catalogService.fieldsOf(table).stream().map(FieldDefinition::getName).collect(Collectors.toSet());
		return accessService.add(table, request, fields);
	}

	@DeleteMapping("/access-rules/{ruleId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(Authentication authentication, @PathVariable UUID tableId, @PathVariable UUID ruleId) {
		accessService.delete(owned(authentication, tableId), ruleId);
	}

	@PostMapping("/execute")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void execute(Authentication authentication, @PathVariable UUID tableId) {
		PlatformPrincipal principal = principal(authentication);
		DataTable table = catalogService.requireInInstance(principal, tableId);
		if (!accessService.can(principal, table, AccessOperation.EXECUTE)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot run this action");
		}
	}

	private DataTable owned(Authentication authentication, UUID tableId) {
		PlatformPrincipal principal = principal(authentication);
		if (!"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can change access rules");
		}
		return catalogService.requireInInstance(principal, tableId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
