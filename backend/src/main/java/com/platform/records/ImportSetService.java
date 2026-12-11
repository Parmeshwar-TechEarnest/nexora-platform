package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.catalog.Names;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.ImportColumnMap;
import com.platform.domain.ImportColumnMapRepository;
import com.platform.domain.ImportResult;
import com.platform.domain.ImportResultRepository;
import com.platform.domain.ImportRow;
import com.platform.domain.ImportRowRepository;
import com.platform.domain.ImportSet;
import com.platform.domain.ImportSetRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ImportSetService {

	private static final int MAX_ROWS = 200;
	private static final TypeReference<LinkedHashMap<String, String>> STRING_MAP = new TypeReference<>() {
	};

	private final ImportSetRepository setRepository;
	private final ImportRowRepository rowRepository;
	private final ImportColumnMapRepository mapRepository;
	private final ImportResultRepository resultRepository;
	private final CatalogService catalogService;
	private final ImportRowWriter rowWriter;
	private final JsonMapper json;

	public ImportSetService(
			ImportSetRepository setRepository,
			ImportRowRepository rowRepository,
			ImportColumnMapRepository mapRepository,
			ImportResultRepository resultRepository,
			CatalogService catalogService,
			ImportRowWriter rowWriter,
			JsonMapper json
	) {
		this.setRepository = setRepository;
		this.rowRepository = rowRepository;
		this.mapRepository = mapRepository;
		this.resultRepository = resultRepository;
		this.catalogService = catalogService;
		this.rowWriter = rowWriter;
		this.json = json;
	}

	@Transactional
	public ImportSetResponse create(PlatformPrincipal principal, CreateImportSetRequest request) {
		requireAdmin(principal);
		DataTable table = catalogService.requireInInstance(principal, request.targetTableId());
		ImportSet set = new ImportSet();
		set.setId(UUID.randomUUID());
		set.setInstanceId(principal.getInstanceId());
		set.setTargetTable(table);
		set.setName(request.name().trim());
		set.setCreatedBy(principal.getUserId());
		set.setCreatedAt(Instant.now());
		setRepository.save(set);
		return toResponse(set, List.of(), List.of());
	}

	@Transactional(readOnly = true)
	public ImportSetResponse get(PlatformPrincipal principal, UUID id) {
		requireAdmin(principal);
		ImportSet set = owned(principal, id);
		return toResponse(set, rowRepository.findByImportSet_IdOrderByPositionAsc(set.getId()), mapRepository.findByImportSet_IdOrderBySourceColumnAsc(set.getId()));
	}

	@Transactional
	public ImportSetResponse stage(PlatformPrincipal principal, UUID id, StageRowsRequest request) {
		requireAdmin(principal);
		ImportSet set = owned(principal, id);
		if (request.rows().size() > MAX_ROWS) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An import can stage 200 rows at a time");
		}
		List<ImportRow> current = rowRepository.findByImportSet_IdOrderByPositionAsc(set.getId());
		int position = current.stream().mapToInt(ImportRow::getPosition).max().orElse(0);
		for (Map<String, String> row : request.rows()) {
			Map<String, String> values = new LinkedHashMap<>();
			if (row != null) {
				for (Map.Entry<String, String> entry : row.entrySet()) {
					String column = entry.getKey() == null ? "" : entry.getKey().trim();
					if (!column.isBlank()) {
						values.put(column, entry.getValue() == null ? "" : entry.getValue());
					}
				}
			}
			if (values.isEmpty()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A row needs a column");
			}
			ImportRow staged = new ImportRow();
			staged.setId(UUID.randomUUID());
			staged.setImportSet(set);
			staged.setPosition(++position);
			staged.setPayload(json.writeValueAsString(values));
			staged.setCreatedAt(Instant.now());
			rowRepository.save(staged);
		}
		return toResponse(set, rowRepository.findByImportSet_IdOrderByPositionAsc(set.getId()), mapRepository.findByImportSet_IdOrderBySourceColumnAsc(set.getId()));
	}

	@Transactional
	public ImportSetResponse map(PlatformPrincipal principal, UUID id, SaveImportMapRequest request) {
		requireAdmin(principal);
		ImportSet set = owned(principal, id);
		List<FieldDefinition> fields = catalogService.fieldsOf(set.getTargetTable());
		List<Resolved> resolved = new ArrayList<>();
		Set<String> sources = new HashSet<>();
		for (SaveImportMapRequest.ColumnMap column : request.columns()) {
			String source = column.source().trim();
			if (!sources.add(source.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The column " + source + " is already mapped");
			}
			resolved.add(new Resolved(source, field(fields, column.target()).getName()));
		}
		mapRepository.deleteByImportSetId(set.getId());
		ImportSet managed = setRepository.findById(set.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Import set not found"));
		List<ImportColumnMap> stored = new ArrayList<>();
		for (Resolved column : resolved) {
			ImportColumnMap map = new ImportColumnMap();
			map.setId(UUID.randomUUID());
			map.setImportSet(managed);
			map.setSourceColumn(column.source());
			map.setTargetField(column.target());
			stored.add(mapRepository.save(map));
		}
		return toResponse(managed, rowRepository.findByImportSet_IdOrderByPositionAsc(managed.getId()), stored);
	}

	@Transactional
	public ImportSetResponse run(PlatformPrincipal principal, UUID id) {
		requireAdmin(principal);
		ImportSet set = owned(principal, id);
		List<ImportColumnMap> columns = mapRepository.findByImportSet_IdOrderBySourceColumnAsc(set.getId());
		if (columns.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Map a column onto a field");
		}
		UUID tableId = set.getTargetTable().getId();
		String targetLabel = set.getTargetTable().getLabel();
		for (ImportRow row : rowRepository.findByImportSet_IdOrderByPositionAsc(set.getId())) {
			ImportResult existing = resultRepository.findByImportRow_Id(row.getId()).orElse(null);
			if (existing != null && "LOADED".equals(existing.getStatus())) {
				continue;
			}
			Map<String, String> staged = read(row.getPayload());
			Map<String, String> values = new LinkedHashMap<>();
			for (ImportColumnMap column : columns) {
				values.put(column.getTargetField(), staged.getOrDefault(column.getSourceColumn(), ""));
			}
			try {
				UUID recordId = rowWriter.load(principal, tableId, values);
				writeResult(row, "LOADED", "", recordId);
			} catch (ResponseStatusException exception) {
				String message = exception.getReason() == null || exception.getReason().isBlank()
						? "This row could not be loaded"
						: exception.getReason();
				writeResult(row, "FAILED", message, null);
			}
		}
		return toResponse(set, rowRepository.findByImportSet_IdOrderByPositionAsc(set.getId()), columns, targetLabel);
	}

	private void writeResult(ImportRow row, String status, String message, UUID recordId) {
		ImportResult result = resultRepository.findByImportRow_Id(row.getId()).orElseGet(() -> {
			ImportResult created = new ImportResult();
			created.setId(UUID.randomUUID());
			created.setImportRow(row);
			return created;
		});
		result.setStatus(status);
		result.setMessage(message);
		result.setRecordId(recordId);
		result.setCreatedAt(Instant.now());
		resultRepository.save(result);
	}

	private FieldDefinition field(List<FieldDefinition> fields, String requested) {
		String label = requested == null ? "" : requested.trim();
		String code = Names.code(label);
		for (FieldDefinition field : fields) {
			if (field.getName().equals(code) || field.getLabel().equalsIgnoreCase(label)) {
				return field;
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown field " + label);
	}

	private ImportSet owned(PlatformPrincipal principal, UUID id) {
		ImportSet set = setRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Import set not found"));
		if (!set.getInstanceId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Import set not found");
		}
		return set;
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can import rows");
		}
	}

	private ImportSetResponse toResponse(ImportSet set, List<ImportRow> rows, List<ImportColumnMap> columns) {
		return toResponse(set, rows, columns, set.getTargetTable().getLabel());
	}

	private ImportSetResponse toResponse(ImportSet set, List<ImportRow> rows, List<ImportColumnMap> columns, String targetLabel) {
		List<ImportSetResponse.ResultResponse> results = new ArrayList<>();
		List<ImportSetResponse.RowResponse> staged = new ArrayList<>();
		for (ImportRow row : rows) {
			staged.add(new ImportSetResponse.RowResponse(row.getId(), row.getPosition(), read(row.getPayload())));
			resultRepository.findByImportRow_Id(row.getId()).ifPresent(result -> results.add(new ImportSetResponse.ResultResponse(
					row.getId(),
					result.getStatus(),
					result.getMessage(),
					result.getRecordId()
			)));
		}
		return new ImportSetResponse(
				set.getId(),
				set.getName(),
				set.getTargetTable().getId(),
				targetLabel,
				staged,
				columns.stream().map(column -> new ImportSetResponse.ColumnResponse(column.getSourceColumn(), column.getTargetField())).toList(),
				results
		);
	}

	private Map<String, String> read(String payload) {
		try {
			Map<String, String> values = json.readValue(payload, STRING_MAP);
			return values == null ? Map.of() : values;
		} catch (RuntimeException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This staged row cannot be read");
		}
	}

	private record Resolved(String source, String target) {
	}

}
