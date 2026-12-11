package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tables/{tableId}/filters")
public class ListFilterController {

	private final ListFilterService listFilterService;

	public ListFilterController(ListFilterService listFilterService) {
		this.listFilterService = listFilterService;
	}

	@GetMapping
	public List<ListFilterResponse> list(Authentication authentication, @PathVariable UUID tableId) {
		return listFilterService.list(principal(authentication), tableId);
	}

	@PostMapping
	public ListFilterResponse create(
			Authentication authentication,
			@PathVariable UUID tableId,
			@RequestBody SaveListFilterRequest request
	) {
		return listFilterService.create(principal(authentication), tableId, request);
	}

	@PutMapping("/{filterId}")
	public ListFilterResponse rename(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID filterId,
			@RequestBody RenameListFilterRequest request
	) {
		return listFilterService.rename(principal(authentication), tableId, filterId, request);
	}

	@DeleteMapping("/{filterId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID filterId
	) {
		listFilterService.delete(principal(authentication), tableId, filterId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
