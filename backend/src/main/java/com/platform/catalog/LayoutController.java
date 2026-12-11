package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tables/{tableId}")
public class LayoutController {

	private final LayoutService layoutService;

	public LayoutController(LayoutService layoutService) {
		this.layoutService = layoutService;
	}

	@GetMapping("/form")
	public FormLayoutResponse form(Authentication authentication, @PathVariable UUID tableId) {
		return layoutService.form(principal(authentication), tableId);
	}

	@PutMapping("/form")
	public FormLayoutResponse saveForm(
			Authentication authentication,
			@PathVariable UUID tableId,
			@Valid @RequestBody SaveFormRequest request
	) {
		return layoutService.saveForm(principal(authentication), tableId, request);
	}

	@GetMapping("/list")
	public ListLayoutResponse list(Authentication authentication, @PathVariable UUID tableId) {
		return layoutService.list(principal(authentication), tableId);
	}

	@PutMapping("/list")
	public ListLayoutResponse saveList(
			Authentication authentication,
			@PathVariable UUID tableId,
			@Valid @RequestBody SaveListRequest request
	) {
		return layoutService.saveList(principal(authentication), tableId, request);
	}

	@GetMapping("/related-lists")
	public List<RelatedListResponse> relatedLists(Authentication authentication, @PathVariable UUID tableId) {
		return layoutService.relatedLists(principal(authentication), tableId);
	}

	@PutMapping("/related-lists")
	public List<RelatedListResponse> saveRelatedLists(
			Authentication authentication,
			@PathVariable UUID tableId,
			@Valid @RequestBody SaveRelatedListsRequest request
	) {
		return layoutService.saveRelatedLists(principal(authentication), tableId, request);
	}

	@GetMapping("/records/{recordId}/related")
	public List<RelatedRecordsResponse> relatedRecords(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId
	) {
		return layoutService.relatedRecords(principal(authentication), tableId, recordId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
