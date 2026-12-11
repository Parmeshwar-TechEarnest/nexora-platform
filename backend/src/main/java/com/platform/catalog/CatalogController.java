package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class CatalogController {

	private final CatalogService catalogService;
	private final LayoutService layoutService;

	public CatalogController(CatalogService catalogService, LayoutService layoutService) {
		this.catalogService = catalogService;
		this.layoutService = layoutService;
	}

	@GetMapping("/groups")
	public List<GroupResponse> groups(Authentication authentication) {
		return catalogService.listGroups(principal(authentication));
	}

	@GetMapping("/tables")
	public List<TableSummaryResponse> tables(Authentication authentication) {
		return catalogService.listTables(principal(authentication));
	}

	@PostMapping("/tables")
	public TableResponse createTable(Authentication authentication, @Valid @RequestBody CreateTableRequest request) {
		TableResponse created = catalogService.createTable(principal(authentication), request);
		layoutService.ensureFor(principal(authentication), created.id());
		return created;
	}

	@PostMapping("/tables/{tableId}/fields")
	public TableResponse addFields(
			Authentication authentication,
			@PathVariable UUID tableId,
			@Valid @RequestBody AddFieldsRequest request
	) {
		TableResponse updated = catalogService.addFields(principal(authentication), tableId, request);
		layoutService.appendMissing(principal(authentication), tableId);
		return updated;
	}

	@GetMapping("/tables/{tableId}")
	public TableResponse table(Authentication authentication, @PathVariable UUID tableId) {
		return catalogService.getTable(principal(authentication), tableId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
