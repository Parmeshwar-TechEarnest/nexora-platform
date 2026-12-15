package com.platform.reports;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.conditions.Condition;
import com.platform.conditions.ConditionDocument;
import com.platform.conditions.ConditionEvaluator;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.SavedReport;
import com.platform.domain.SavedReportRepository;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ReportService {

	private final SavedReportRepository reports;
	private final CatalogService catalogService;
	private final RecordService recordService;
	private final JsonMapper json = JsonMapper.builder().build();

	public ReportService(SavedReportRepository reports, CatalogService catalogService, RecordService recordService) {
		this.reports = reports;
		this.catalogService = catalogService;
		this.recordService = recordService;
	}

	@Transactional(readOnly = true)
	public List<ReportSummaryResponse> list(PlatformPrincipal principal) {
		requireAdmin(principal);
		return reports.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(this::summary)
				.toList();
	}

	@Transactional
	public ReportSummaryResponse create(PlatformPrincipal principal, CreateReportRequest request) {
		requireAdmin(principal);
		String name = request == null || request.name() == null ? "" : request.name().trim();
		if (name.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
		}
		if (name.length() > 80) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name must be 80 characters or fewer");
		}
		if (request == null || request.tableId() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a table");
		}
		DataTable table = catalogService.requireReadable(principal, request.tableId());
		if (reports.existsByInstanceIdAndNameIgnoreCase(principal.getInstanceId(), name)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That report name is already used");
		}
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		List<Condition> conditions = normalize(fields, request.conditions());
		SavedReport report = new SavedReport();
		report.setId(UUID.randomUUID());
		report.setInstanceId(principal.getInstanceId());
		report.setCreatedBy(principal.getUserId());
		report.setTable(table);
		report.setName(name);
		report.setConditionsJson(json.writeValueAsString(new ConditionDocument(conditions)));
		report.setCreatedAt(Instant.now());
		return summary(reports.save(report));
	}

	@Transactional
	public ReportRunResponse open(PlatformPrincipal principal, UUID reportId) {
		requireAdmin(principal);
		SavedReport report = owned(principal, reportId);
		DataTable table = catalogService.requireReadable(principal, report.getTable().getId());
		List<Condition> conditions = conditionsOf(report);
		long count = recordService.list(principal, table.getId(), conditions).size();
		return new ReportRunResponse(
				report.getId(),
				report.getName(),
				table.getId(),
				table.getLabel(),
				report.getCreatedAt(),
				count,
				Instant.now(),
				conditions
		);
	}

	@Transactional(readOnly = true)
	public byte[] exportCsv(PlatformPrincipal principal, UUID reportId) {
		requireAdmin(principal);
		SavedReport report = owned(principal, reportId);
		DataTable table = catalogService.requireReadable(principal, report.getTable().getId());
		List<Condition> conditions = conditionsOf(report);
		List<FieldDefinition> fields = catalogService.fieldsOf(table).stream()
				.filter(field -> field.getFieldType() != FieldType.JOURNAL)
				.toList();
		List<RecordResponse> rows = recordService.list(principal, table.getId(), conditions);
		StringBuilder csv = new StringBuilder();
		csv.append(escape("id"));
		for (FieldDefinition field : fields) {
			csv.append(',').append(escape(field.getName()));
		}
		csv.append('\n');
		for (RecordResponse row : rows) {
			Map<String, String> values = row.values() == null ? Map.of() : row.values();
			csv.append(escape(row.id().toString()));
			for (FieldDefinition field : fields) {
				csv.append(',').append(escape(values.getOrDefault(field.getName(), "")));
			}
			csv.append('\n');
		}
		return csv.toString().getBytes(StandardCharsets.UTF_8);
	}

	@Transactional
	public void delete(PlatformPrincipal principal, UUID reportId) {
		requireAdmin(principal);
		reports.delete(owned(principal, reportId));
	}

	private SavedReport owned(PlatformPrincipal principal, UUID reportId) {
		return reports.findByIdAndInstanceId(reportId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));
	}

	private ReportSummaryResponse summary(SavedReport report) {
		return new ReportSummaryResponse(
				report.getId(),
				report.getName(),
				report.getTable().getId(),
				report.getTable().getLabel(),
				report.getCreatedAt(),
				conditionsOf(report)
		);
	}

	private List<Condition> conditionsOf(SavedReport report) {
		if (report.getConditionsJson() == null || report.getConditionsJson().isBlank()) {
			return List.of();
		}
		ConditionDocument document = json.readValue(report.getConditionsJson(), ConditionDocument.class);
		return document.conditions() == null ? List.of() : List.copyOf(document.conditions());
	}

	private List<Condition> normalize(List<FieldDefinition> fields, List<Condition> requested) {
		if (requested == null || requested.isEmpty()) {
			return List.of();
		}
		List<Condition> normalized = new ArrayList<>();
		for (Condition condition : requested) {
			normalized.add(check(fields, condition));
		}
		return List.copyOf(normalized);
	}

	private Condition check(List<FieldDefinition> fields, Condition condition) {
		String fieldName = condition == null || condition.field() == null ? "" : condition.field().trim();
		FieldDefinition field = fields.stream()
				.filter(item -> item.getName().equals(fieldName) && item.getFieldType() != FieldType.JOURNAL)
				.findFirst()
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a field on this table"));
		String operator = condition.operator() == null ? "" : condition.operator().trim();
		if (!ConditionEvaluator.OPERATORS.contains(operator)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a filter");
		}
		String value = condition.value() == null ? "" : condition.value().trim();
		if (ConditionEvaluator.requiresValue(operator) && value.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a value to filter by");
		}
		boolean or = condition != null && condition.orJoin();
		return new Condition(field.getName(), operator, value, or);
	}

	private static String escape(String value) {
		String text = value == null ? "" : value;
		if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
			return "\"" + text.replace("\"", "\"\"") + "\"";
		}
		return text;
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can manage reports");
		}
	}

}
