package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.AccessService;
import com.platform.catalog.CatalogService;
import com.platform.catalog.PhysicalTableStore;
import com.platform.catalog.PhysicalTableStore.StoredRecord;
import com.platform.catalog.TableSummaryResponse;
import com.platform.conditions.SqlPredicate;
import com.platform.domain.AccessOperation;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SearchService {

	static final int LIMIT = 15;
	static final int PER_TABLE = 5;

	private final CatalogService catalogService;
	private final PhysicalTableStore physicalTableStore;
	private final AccessService accessService;

	public SearchService(
			CatalogService catalogService,
			PhysicalTableStore physicalTableStore,
			AccessService accessService
	) {
		this.catalogService = catalogService;
		this.physicalTableStore = physicalTableStore;
		this.accessService = accessService;
	}

	@Transactional(readOnly = true)
	public List<SearchHitResponse> search(PlatformPrincipal principal, String query) {
		String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		if (needle.length() < 2) {
			return List.of();
		}
		List<SearchHitResponse> hits = new ArrayList<>();
		for (TableSummaryResponse tableSummary : catalogService.listTables(principal)) {
			if (hits.size() >= LIMIT) {
				break;
			}
			DataTable table = catalogService.requireReadable(principal, tableSummary.id());
			List<FieldDefinition> fields = catalogService.fieldsOf(table);
			List<String> searchable = fields.stream()
					.filter(field -> field.getFieldType() == FieldType.TEXT || field.getFieldType() == FieldType.CHOICE)
					.map(FieldDefinition::getName)
					.toList();
			if (searchable.isEmpty()) {
				continue;
			}
			Set<String> fieldNames = fields.stream()
					.filter(field -> field.getFieldType() != FieldType.JOURNAL)
					.map(FieldDefinition::getName)
					.collect(Collectors.toSet());
			SqlPredicate rowAccess = accessService.rowPredicate(principal, table, AccessOperation.READ, fieldNames);
			int remaining = LIMIT - hits.size();
			int take = Math.min(PER_TABLE, remaining);
			for (StoredRecord record : physicalTableStore.search(
					table.getStorageName(),
					principal.getInstanceId(),
					fields,
					searchable,
					needle,
					rowAccess,
					take
			)) {
				if (!accessService.canRow(principal, table, AccessOperation.READ, record.values())) {
					continue;
				}
				hits.add(new SearchHitResponse(
						tableSummary.id(),
						tableSummary.label(),
						record.id(),
						text(record.values().get("number")),
						text(record.values().get("short_description"))
				));
				if (hits.size() == LIMIT) {
					return hits;
				}
			}
		}
		return hits;
	}

	private static String text(String value) {
		return value == null ? "" : value;
	}

}
