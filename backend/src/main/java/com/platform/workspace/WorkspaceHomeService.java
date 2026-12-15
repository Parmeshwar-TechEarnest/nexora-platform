package com.platform.workspace;

import com.platform.auth.PlatformPrincipal;
import com.platform.behavior.ApprovalResponse;
import com.platform.behavior.BehaviorService;
import com.platform.behavior.NotificationResponse;
import com.platform.catalog.CatalogService;
import com.platform.conditions.Condition;
import com.platform.conditions.ConditionEvaluator;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class WorkspaceHomeService {

	private static final int TABLE_CAP = 12;
	private static final int ITEM_CAP = 8;
	private static final int NOTICE_CAP = 5;

	private final BehaviorService behaviorService;
	private final RecordService recordService;
	private final CatalogService catalogService;
	private final DataTableRepository tableRepository;

	public WorkspaceHomeService(
			BehaviorService behaviorService,
			RecordService recordService,
			CatalogService catalogService,
			DataTableRepository tableRepository
	) {
		this.behaviorService = behaviorService;
		this.recordService = recordService;
		this.catalogService = catalogService;
		this.tableRepository = tableRepository;
	}

	/** No outer transaction: per-table access failures must not mark the whole home call rollback-only. */
	public WorkspaceHomeResponse home(PlatformPrincipal principal) {
		boolean agent = isAgent(principal);
		String persona = agent ? "agent" : "employee";

		List<ApprovalResponse> pending = behaviorService.approvals(principal).stream()
				.filter(item -> "PENDING".equalsIgnoreCase(item.decision()))
				.sorted(Comparator.comparing(ApprovalResponse::askedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
				.toList();
		List<WorkspaceHomeApproval> approvalItems = pending.stream()
				.limit(ITEM_CAP)
				.map(item -> new WorkspaceHomeApproval(item.id(), item.flowName(), item.tableId(), item.recordId(), item.askedAt()))
				.toList();

		List<NotificationResponse> notices = behaviorService.notifications(principal).stream()
				.sorted(Comparator.comparing(NotificationResponse::createdAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
				.toList();
		List<WorkspaceHomeNotice> noticeItems = notices.stream()
				.limit(NOTICE_CAP)
				.map(item -> new WorkspaceHomeNotice(item.id(), item.subject(), item.body(), item.createdAt()))
				.toList();

		List<DataTable> taskTables = tableRepository.findTaskTables(principal.getInstanceId()).stream()
				.sorted(Comparator.comparing(DataTable::getLabel, String.CASE_INSENSITIVE_ORDER))
				.limit(TABLE_CAP)
				.toList();

		List<WorkspaceHomeItem> myWork = new ArrayList<>();
		List<WorkspaceHomeItem> myRequests = new ArrayList<>();
		List<WorkspaceHomeItem> unassigned = new ArrayList<>();
		int myWorkCount = 0;
		int myRequestsCount = 0;
		int unassignedCount = 0;

		for (DataTable table : taskTables) {
			Set<String> fields;
			try {
				catalogService.requireReadable(principal, table.getId());
				fields = fieldNames(catalogService.fieldsOf(table));
			} catch (RuntimeException ignored) {
				continue;
			}

			if (fields.contains("assigned_to")) {
				List<RecordResponse> assigned = openRows(principal, table, fields, List.of(
						new Condition("assigned_to", "is", ConditionEvaluator.ME)
				));
				myWorkCount += assigned.size();
				appendItems(myWork, table, assigned);
			}

			if (fields.contains("opened_for")) {
				List<RecordResponse> opened = openRows(principal, table, fields, List.of(
						new Condition("opened_for", "is", ConditionEvaluator.ME)
				));
				myRequestsCount += opened.size();
				appendItems(myRequests, table, opened);
			}

			if (agent && fields.contains("assigned_to")) {
				List<RecordResponse> openUnassigned = openRows(principal, table, fields, List.of(
						new Condition("assigned_to", "is empty", "")
				));
				unassignedCount += openUnassigned.size();
				appendItems(unassigned, table, openUnassigned);
			}
		}

		return new WorkspaceHomeResponse(
				persona,
				trim(myWork),
				myWorkCount,
				trim(myRequests),
				myRequestsCount,
				agent ? trim(unassigned) : List.of(),
				agent ? unassignedCount : 0,
				approvalItems,
				pending.size(),
				noticeItems,
				notices.size()
		);
	}

	private List<RecordResponse> openRows(
			PlatformPrincipal principal,
			DataTable table,
			Set<String> fields,
			List<Condition> base
	) {
		List<Condition> filters = new ArrayList<>(base);
		if (fields.contains("state")) {
			filters.add(new Condition("state", "is not", "Closed"));
		}
		try {
			return recordService.list(principal, table.getId(), filters);
		} catch (RuntimeException ignored) {
			return List.of();
		}
	}

	private void appendItems(List<WorkspaceHomeItem> target, DataTable table, List<RecordResponse> rows) {
		if (target.size() >= ITEM_CAP) {
			return;
		}
		for (RecordResponse row : rows) {
			if (target.size() >= ITEM_CAP) {
				return;
			}
			Map<String, String> values = row.values() == null ? Map.of() : row.values();
			String number = text(values.get("number"));
			String shortDescription = text(values.get("short_description"));
			if (shortDescription.isBlank()) {
				shortDescription = text(values.get("subject"));
			}
			target.add(new WorkspaceHomeItem(
					table.getId(),
					table.getLabel(),
					row.id(),
					number.isBlank() ? row.id().toString().substring(0, 8) : number,
					shortDescription.isBlank() ? table.getLabel() : shortDescription,
					text(values.get("state"))
			));
		}
	}

	private static List<WorkspaceHomeItem> trim(List<WorkspaceHomeItem> items) {
		if (items.size() <= ITEM_CAP) {
			return List.copyOf(items);
		}
		return List.copyOf(items.subList(0, ITEM_CAP));
	}

	private static Set<String> fieldNames(List<FieldDefinition> fields) {
		Set<String> names = new HashSet<>();
		for (FieldDefinition field : fields) {
			names.add(field.getName());
		}
		return names;
	}

	private static boolean isAgent(PlatformPrincipal principal) {
		if ("ADMIN".equals(principal.getRole()) || principal.getRoles().contains("ADMIN")) {
			return true;
		}
		if (principal.getRoles().contains("HR_AGENT")) {
			return true;
		}
		for (String role : principal.getRoles()) {
			String code = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
			if (code.endsWith("_AGENT") || "ITIL".equals(code) || "AGENT".equals(code)) {
				return true;
			}
		}
		return false;
	}

	private static String text(String value) {
		return value == null ? "" : value.trim();
	}
}
