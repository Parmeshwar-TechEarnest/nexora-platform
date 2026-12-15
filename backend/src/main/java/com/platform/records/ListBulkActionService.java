package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ListBulkActionService {

	private static final int MAX_IDS = 100;
	private static final String ASSIGN = "ASSIGN";
	private static final String TAG = "TAG";

	private final CatalogService catalogService;
	private final RecordService recordService;
	private final RecordTagService recordTagService;

	public ListBulkActionService(
			CatalogService catalogService,
			RecordService recordService,
			RecordTagService recordTagService
	) {
		this.catalogService = catalogService;
		this.recordService = recordService;
		this.recordTagService = recordTagService;
	}

	public BulkListActionResponse run(PlatformPrincipal principal, UUID tableId, BulkListActionRequest request) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		String action = request == null || request.action() == null ? "" : request.action().trim().toUpperCase(Locale.ROOT);
		if (!ASSIGN.equals(action) && !TAG.equals(action)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose Assign or Tag");
		}
		List<UUID> ids = uniqueIds(request == null ? null : request.recordIds());
		if (ids.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least one record");
		}
		if (ids.size() > MAX_IDS) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at most " + MAX_IDS + " records");
		}
		if (ASSIGN.equals(action)) {
			return assign(principal, table, ids, request.assignedTo());
		}
		return tag(principal, tableId, ids, request.tagName());
	}

	private BulkListActionResponse assign(PlatformPrincipal principal, DataTable table, List<UUID> ids, String assignedTo) {
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		boolean hasAssignee = fields.stream().anyMatch(field ->
				"assigned_to".equals(field.getName()) && field.getFieldType() == FieldType.REFERENCE);
		if (!hasAssignee) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This table has no assigned_to field");
		}
		String target = assignedTo == null ? "" : assignedTo.trim();
		List<RecordResponse> updated = new ArrayList<>();
		List<String> errors = new ArrayList<>();
		for (UUID recordId : ids) {
			try {
				RecordResponse current = recordService.get(principal, table.getId(), recordId);
				Map<String, String> values = new LinkedHashMap<>(current.values() == null ? Map.of() : current.values());
				values.put("assigned_to", target);
				updated.add(recordService.update(principal, table.getId(), recordId, new SaveRecordRequest(values)));
			} catch (ResponseStatusException exception) {
				errors.add(recordId + ": " + exception.getReason());
			} catch (RuntimeException exception) {
				errors.add(recordId + ": Unable to assign");
			}
		}
		return new BulkListActionResponse(ASSIGN, updated.size(), errors.size(), List.copyOf(errors), List.copyOf(updated));
	}

	private BulkListActionResponse tag(PlatformPrincipal principal, UUID tableId, List<UUID> ids, String tagName) {
		List<RecordResponse> touched = new ArrayList<>();
		List<String> errors = new ArrayList<>();
		SaveRecordTagRequest tagRequest = new SaveRecordTagRequest(tagName);
		for (UUID recordId : ids) {
			try {
				recordTagService.add(principal, tableId, recordId, tagRequest);
				touched.add(recordService.get(principal, tableId, recordId));
			} catch (ResponseStatusException exception) {
				errors.add(recordId + ": " + exception.getReason());
			} catch (RuntimeException exception) {
				errors.add(recordId + ": Unable to tag");
			}
		}
		return new BulkListActionResponse(TAG, touched.size(), errors.size(), List.copyOf(errors), List.copyOf(touched));
	}

	private List<UUID> uniqueIds(List<UUID> recordIds) {
		if (recordIds == null || recordIds.isEmpty()) {
			return List.of();
		}
		Set<UUID> unique = new LinkedHashSet<>();
		for (UUID id : recordIds) {
			if (id != null) {
				unique.add(id);
			}
		}
		return List.copyOf(unique);
	}

}
