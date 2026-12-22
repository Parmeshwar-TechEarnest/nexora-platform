package com.platform.schema;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.catalog.TableSummaryResponse;
import com.platform.domain.DataTable;
import com.platform.domain.DictionaryOverride;
import com.platform.domain.DictionaryOverrideRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldDependency;
import com.platform.domain.FieldDependencyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class SchemaService {

	private final CatalogService catalogService;
	private final DictionaryOverrideRepository overrides;
	private final FieldDependencyRepository dependencies;

	public SchemaService(
			CatalogService catalogService,
			DictionaryOverrideRepository overrides,
			FieldDependencyRepository dependencies
	) {
		this.catalogService = catalogService;
		this.overrides = overrides;
		this.dependencies = dependencies;
	}

	@Transactional(readOnly = true)
	public SchemaResponses.SchemaMapResponse schemaMap(PlatformPrincipal principal) {
		List<TableSummaryResponse> tables = catalogService.listTables(principal);
		List<SchemaResponses.SchemaNode> nodes = new ArrayList<>();
		List<SchemaResponses.SchemaEdge> edges = new ArrayList<>();

		for (TableSummaryResponse summary : tables) {
			DataTable table = catalogService.requireReadable(principal, summary.id());
			List<FieldDefinition> fields = catalogService.fieldsOf(table);
			nodes.add(new SchemaResponses.SchemaNode(table.getId(), table.getLabel(), table.isExtendsTask(), fields.size()));
			if (table.isExtendsTask()) {
				edges.add(new SchemaResponses.SchemaEdge(table.getId(), table.getLabel(), "extends", "EXTENDS", "Task"));
			}
			for (FieldDefinition field : fields) {
				if (field.getReferenceTable() != null) {
					edges.add(new SchemaResponses.SchemaEdge(
							table.getId(),
							table.getLabel(),
							field.getName(),
							"REFERENCE",
							field.getReferenceTable().getLabel()
					));
				}
			}
		}
		return new SchemaResponses.SchemaMapResponse(nodes, edges);
	}

	@Transactional(readOnly = true)
	public List<SchemaResponses.DictionaryOverrideResponse> listOverrides(PlatformPrincipal principal, UUID tableId) {
		catalogService.requireReadable(principal, tableId);
		return overrides.findByInstanceIdAndTableIdOrderByFieldNameAsc(principal.getInstanceId(), tableId).stream()
				.map(this::toOverrideResponse)
				.toList();
	}

	@Transactional
	public SchemaResponses.DictionaryOverrideResponse saveOverride(
			PlatformPrincipal principal,
			SchemaRequests.SaveOverrideRequest request
	) {
		requireAdmin(principal);
		catalogService.requireReadable(principal, request.tableId());
		Instant now = Instant.now();
		DictionaryOverride entity = new DictionaryOverride();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setTableId(request.tableId());
		entity.setFieldName(request.fieldName().trim());
		entity.setOverrideLabel(request.overrideLabel() == null ? "" : request.overrideLabel().trim());
		entity.setDefaultValue(request.defaultValue() == null ? "" : request.defaultValue().trim());
		entity.setMandatory(request.mandatory());
		entity.setReadOnly(request.readOnly());
		entity.setCreatedAt(now);
		entity.setUpdatedAt(now);
		overrides.save(entity);
		return toOverrideResponse(entity);
	}

	@Transactional(readOnly = true)
	public List<SchemaResponses.FieldDependencyResponse> listDependencies(PlatformPrincipal principal, UUID tableId) {
		catalogService.requireReadable(principal, tableId);
		return dependencies.findByInstanceIdAndTableIdOrderByControllerFieldAsc(principal.getInstanceId(), tableId).stream()
				.map(this::toDependencyResponse)
				.toList();
	}

	@Transactional
	public SchemaResponses.FieldDependencyResponse saveDependency(
			PlatformPrincipal principal,
			SchemaRequests.SaveDependencyRequest request
	) {
		requireAdmin(principal);
		catalogService.requireReadable(principal, request.tableId());
		FieldDependency entity = new FieldDependency();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setTableId(request.tableId());
		entity.setControllerField(request.controllerField().trim());
		entity.setControllerValue(request.controllerValue().trim());
		entity.setDependentField(request.dependentField().trim());
		entity.setAllowedValues(request.allowedValues() == null ? "" : request.allowedValues().trim());
		entity.setCreatedAt(Instant.now());
		dependencies.save(entity);
		return toDependencyResponse(entity);
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equalsIgnoreCase(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
		}
	}

	private SchemaResponses.DictionaryOverrideResponse toOverrideResponse(DictionaryOverride e) {
		return new SchemaResponses.DictionaryOverrideResponse(
				e.getId(), e.getTableId(), e.getFieldName(), e.getOverrideLabel(),
				e.getDefaultValue(), e.isMandatory(), e.isReadOnly(), e.getUpdatedAt()
		);
	}

	private SchemaResponses.FieldDependencyResponse toDependencyResponse(FieldDependency e) {
		return new SchemaResponses.FieldDependencyResponse(
				e.getId(), e.getTableId(), e.getControllerField(), e.getControllerValue(),
				e.getDependentField(), e.getAllowedValues(), e.getCreatedAt()
		);
	}
}
