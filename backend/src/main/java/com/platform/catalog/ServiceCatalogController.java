package com.platform.catalog;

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
@RequestMapping("/api/catalogs")
public class ServiceCatalogController {

	private final ServiceCatalogService catalogService;
	private final CatalogItemUiPolicyService itemUiPolicyService;
	private final CatalogItemClientScriptService itemClientScriptService;

	public ServiceCatalogController(
			ServiceCatalogService catalogService,
			CatalogItemUiPolicyService itemUiPolicyService,
			CatalogItemClientScriptService itemClientScriptService
	) {
		this.catalogService = catalogService;
		this.itemUiPolicyService = itemUiPolicyService;
		this.itemClientScriptService = itemClientScriptService;
	}

	@GetMapping
	public List<CatalogListResponse> list(Authentication authentication) {
		return catalogService.list(principal(authentication));
	}

	@GetMapping("/admin")
	public CatalogAdminResponse adminList(Authentication authentication) {
		return catalogService.adminList(principal(authentication));
	}

	@PutMapping("/{catalogId}/categories")
	public CatalogAdminResponse.CatalogAdmin saveCategories(
			Authentication authentication,
			@PathVariable UUID catalogId,
			@Valid @RequestBody CatalogCategoryRequest request
	) {
		return catalogService.saveCategories(principal(authentication), catalogId, request);
	}

	@PutMapping("/items/{itemId}/meta")
	public CatalogAdminResponse.ItemAdmin saveItemMeta(
			Authentication authentication,
			@PathVariable UUID itemId,
			@Valid @RequestBody CatalogItemMetaRequest request
	) {
		return catalogService.saveItemMeta(principal(authentication), itemId, request);
	}

	@PutMapping("/items/{itemId}/availability")
	public CatalogAdminResponse.ItemAdmin saveAvailability(
			Authentication authentication,
			@PathVariable UUID itemId,
			@Valid @RequestBody CatalogAvailabilityRequest request
	) {
		return catalogService.saveAvailability(principal(authentication), itemId, request);
	}

	@GetMapping("/order-guides")
	public List<CatalogOrderGuideResponse> listOrderGuides(Authentication authentication) {
		return catalogService.listOrderGuides(principal(authentication));
	}

	@PutMapping("/order-guides")
	public CatalogOrderGuideResponse saveOrderGuide(
			Authentication authentication,
			@Valid @RequestBody CatalogOrderGuideRequest request
	) {
		return catalogService.saveOrderGuide(principal(authentication), request);
	}

	@PostMapping("/order-guides/{guideId}/submit")
	public CatalogOrderGuideSubmitResponse submitOrderGuide(
			Authentication authentication,
			@PathVariable UUID guideId,
			@Valid @RequestBody CatalogOrderGuideSubmitRequest request
	) {
		return catalogService.submitOrderGuide(principal(authentication), guideId, request);
	}

	@GetMapping("/variable-sets")
	public List<CatalogVariableSetResponse> listVariableSets(Authentication authentication) {
		return catalogService.listVariableSets(principal(authentication));
	}

	@PutMapping("/variable-sets")
	public CatalogVariableSetResponse saveVariableSet(
			Authentication authentication,
			@Valid @RequestBody CatalogVariableSetRequest request
	) {
		return catalogService.saveVariableSet(principal(authentication), request);
	}

	@PutMapping("/items/{itemId}/variable-sets")
	public CatalogItemSetsResponse replaceItemVariableSets(
			Authentication authentication,
			@PathVariable UUID itemId,
			@Valid @RequestBody CatalogItemSetsRequest request
	) {
		return catalogService.replaceItemVariableSets(principal(authentication), itemId, request);
	}

	@GetMapping("/items/{itemId}/producer")
	public CatalogProducerResponse getProducer(
			Authentication authentication,
			@PathVariable UUID itemId
	) {
		return catalogService.getProducer(principal(authentication), itemId);
	}

	@PutMapping("/items/{itemId}/producer")
	public CatalogProducerResponse saveProducer(
			Authentication authentication,
			@PathVariable UUID itemId,
			@Valid @RequestBody CatalogProducerRequest request
	) {
		return catalogService.saveProducer(principal(authentication), itemId, request);
	}

	@PutMapping("/items/{itemId}/variables")
	public CatalogVariableResponse replaceVariables(
			Authentication authentication,
			@PathVariable UUID itemId,
			@Valid @RequestBody CatalogVariableRequest request
	) {
		return catalogService.replaceVariables(principal(authentication), itemId, request);
	}

	@GetMapping("/items/{itemId}/ui-policies")
	public List<UiPolicyResponse> listItemUiPolicies(Authentication authentication, @PathVariable UUID itemId) {
		return itemUiPolicyService.list(principal(authentication), itemId);
	}

	@PostMapping("/items/{itemId}/ui-policies")
	public UiPolicyResponse createItemUiPolicy(
			Authentication authentication,
			@PathVariable UUID itemId,
			@RequestBody SaveUiPolicyRequest request
	) {
		return itemUiPolicyService.create(principal(authentication), itemId, request);
	}

	@GetMapping("/items/{itemId}/client-scripts")
	public List<ClientScriptResponse> listItemClientScripts(Authentication authentication, @PathVariable UUID itemId) {
		return itemClientScriptService.list(principal(authentication), itemId);
	}

	@PostMapping("/items/{itemId}/client-scripts")
	public ClientScriptResponse createItemClientScript(
			Authentication authentication,
			@PathVariable UUID itemId,
			@RequestBody SaveClientScriptRequest request
	) {
		return itemClientScriptService.create(principal(authentication), itemId, request);
	}

	@GetMapping("/requests/{requestId}/variables")
	public CatalogAnswerResponse listAnswers(
			Authentication authentication,
			@PathVariable UUID requestId
	) {
		return catalogService.listAnswers(principal(authentication), requestId);
	}

	@PostMapping("/items/{itemId}/submit")
	public CatalogSubmitResponse submit(
			Authentication authentication,
			@PathVariable UUID itemId,
			@Valid @RequestBody CatalogSubmitRequest request
	) {
		return catalogService.submit(principal(authentication), itemId, request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
