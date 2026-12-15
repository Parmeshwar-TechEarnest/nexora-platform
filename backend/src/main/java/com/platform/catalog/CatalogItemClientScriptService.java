package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.CatalogClientScript;
import com.platform.domain.CatalogClientScriptRepository;
import com.platform.domain.CatalogItem;
import com.platform.domain.CatalogItemRepository;
import com.platform.domain.ServiceCatalog;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class CatalogItemClientScriptService {

	private static final Set<String> WHEN_TYPES = Set.of("ON_LOAD", "ON_CHANGE", "ON_SUBMIT");

	private final CatalogItemRepository itemRepository;
	private final CatalogClientScriptRepository scriptRepository;
	private final ServiceCatalogService catalogService;

	public CatalogItemClientScriptService(
			CatalogItemRepository itemRepository,
			CatalogClientScriptRepository scriptRepository,
			@Lazy ServiceCatalogService catalogService
	) {
		this.itemRepository = itemRepository;
		this.scriptRepository = scriptRepository;
		this.catalogService = catalogService;
	}

	@Transactional(readOnly = true)
	public List<ClientScriptResponse> list(PlatformPrincipal principal, UUID itemId) {
		requireItem(principal, itemId);
		return scriptRepository.findByItemIdOrderByCreatedAtAsc(itemId).stream()
				.map(this::response)
				.toList();
	}

	@Transactional
	public ClientScriptResponse create(PlatformPrincipal principal, UUID itemId, SaveClientScriptRequest request) {
		catalogService.requireAdminAccess(principal);
		CatalogItem item = requireItem(principal, itemId);
		String name = request == null || request.name() == null ? "" : request.name().trim();
		if (name.isEmpty() || name.length() > 120) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a short name for the script");
		}
		String whenType = request == null || request.whenType() == null
				? ""
				: request.whenType().trim().toUpperCase(Locale.ROOT);
		if (!WHEN_TYPES.contains(whenType)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose on load, on change, or on submit");
		}
		String fieldName = null;
		if ("ON_CHANGE".equals(whenType)) {
			fieldName = variableLabel(catalogService.effectiveVariableLabels(item.getId()), request == null ? null : request.fieldName());
		}
		String script = request == null || request.script() == null ? "" : request.script().trim();
		if (script.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the script");
		}
		if (script.length() > 20000) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keep the script under 20,000 characters");
		}
		ClientScriptService.rejectUnsafe(script);
		boolean active = request == null || request.active() == null || Boolean.TRUE.equals(request.active());
		CatalogClientScript row = new CatalogClientScript();
		row.setId(UUID.randomUUID());
		row.setInstanceId(principal.getInstanceId());
		row.setItemId(item.getId());
		row.setName(name);
		row.setWhenType(whenType);
		row.setFieldName(fieldName);
		row.setScript(script);
		row.setActive(active);
		row.setCreatedAt(Instant.now());
		scriptRepository.save(row);
		return response(row);
	}

	private String variableLabel(List<String> labels, String requested) {
		String name = requested == null ? "" : requested.trim();
		for (String label : labels) {
			if (label.equalsIgnoreCase(name)) {
				return label;
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a variable on this catalog item for on change");
	}

	private CatalogItem requireItem(PlatformPrincipal principal, UUID itemId) {
		CatalogItem item = itemRepository.findById(itemId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog item not found"));
		ServiceCatalog catalog = item.getCatalog();
		if (!catalog.getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog item not found");
		}
		return item;
	}

	private ClientScriptResponse response(CatalogClientScript script) {
		return new ClientScriptResponse(
				script.getId(),
				script.getName(),
				script.getWhenType(),
				script.getFieldName(),
				script.getScript(),
				script.isActive()
		);
	}

}
