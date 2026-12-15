package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.AccessService;
import com.platform.catalog.CatalogListResponse;
import com.platform.catalog.CatalogService;
import com.platform.catalog.PhysicalTableStore;
import com.platform.catalog.PhysicalTableStore.StoredRecord;
import com.platform.catalog.ServiceCatalogService;
import com.platform.catalog.TableSummaryResponse;
import com.platform.conditions.SqlPredicate;
import com.platform.domain.AccessOperation;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SearchService {

	public static final String KIND_RECORD = "RECORD";
	public static final String KIND_KNOWLEDGE = "KNOWLEDGE";
	public static final String KIND_CATALOG = "CATALOG";

	static final int LIMIT = 18;
	static final int PER_TABLE = 4;
	static final int CATALOG_LIMIT = 6;

	private final CatalogService catalogService;
	private final PhysicalTableStore physicalTableStore;
	private final AccessService accessService;
	private final ServiceCatalogService serviceCatalogService;

	public SearchService(
			CatalogService catalogService,
			PhysicalTableStore physicalTableStore,
			AccessService accessService,
			ServiceCatalogService serviceCatalogService
	) {
		this.catalogService = catalogService;
		this.physicalTableStore = physicalTableStore;
		this.accessService = accessService;
		this.serviceCatalogService = serviceCatalogService;
	}

	/** No outer transaction: skipped tables must not mark the whole search rollback-only. */
	public List<SearchHitResponse> search(PlatformPrincipal principal, String query) {
		String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		if (needle.length() < 2) {
			return List.of();
		}
		List<SearchHitResponse> hits = new ArrayList<>();
		searchTables(principal, needle, hits);
		if (hits.size() < LIMIT) {
			searchCatalog(principal, needle, hits);
		}
		return hits;
	}

	private void searchTables(PlatformPrincipal principal, String needle, List<SearchHitResponse> hits) {
		List<TableSummaryResponse> tables;
		try {
			tables = catalogService.listTables(principal);
		} catch (RuntimeException ignored) {
			return;
		}
		for (TableSummaryResponse tableSummary : tables) {
			if (hits.size() >= LIMIT) {
				return;
			}
			boolean knowledge = isKnowledgeTable(tableSummary.label());
			DataTable table;
			List<FieldDefinition> fields;
			try {
				table = catalogService.requireReadable(principal, tableSummary.id());
				fields = catalogService.fieldsOf(table);
			} catch (RuntimeException ignored) {
				continue;
			}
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
			List<StoredRecord> found;
			try {
				found = physicalTableStore.search(
						table.getStorageName(),
						principal.getInstanceId(),
						fields,
						searchable,
						needle,
						rowAccess,
						take
				);
			} catch (RuntimeException ignored) {
				continue;
			}
			for (StoredRecord record : found) {
				if (!accessService.canRow(principal, table, AccessOperation.READ, record.values())) {
					continue;
				}
				String number = text(record.values().get("number"));
				String shortDescription = text(record.values().get("short_description"));
				if (shortDescription.isBlank()) {
					shortDescription = text(record.values().get("subject"));
				}
				String kind = knowledge ? KIND_KNOWLEDGE : KIND_RECORD;
				String href = "/tables/" + tableSummary.id() + "?open=" + record.id();
				hits.add(new SearchHitResponse(
						kind,
						tableSummary.id(),
						tableSummary.label(),
						record.id(),
						number,
						shortDescription,
						href
				));
				if (hits.size() >= LIMIT) {
					return;
				}
			}
		}
	}

	private void searchCatalog(PlatformPrincipal principal, String needle, List<SearchHitResponse> hits) {
		List<CatalogListResponse> catalogs;
		try {
			catalogs = serviceCatalogService.list(principal);
		} catch (RuntimeException ignored) {
			return;
		}
		int added = 0;
		for (CatalogListResponse catalog : catalogs) {
			for (CatalogListResponse.ItemResponse item : catalog.items()) {
				if (hits.size() >= LIMIT || added >= CATALOG_LIMIT) {
					return;
				}
				String haystack = (item.name() + " " + nullToEmpty(item.detail()) + " " + nullToEmpty(item.topic()) + " " + catalog.name())
						.toLowerCase(Locale.ROOT);
				if (!haystack.contains(needle)) {
					continue;
				}
				hits.add(new SearchHitResponse(
						KIND_CATALOG,
						null,
						catalog.name(),
						item.id(),
						"",
						item.name(),
						"/catalog?item=" + item.id()
				));
				added++;
			}
		}
	}

	private static boolean isKnowledgeTable(String label) {
		String value = label == null ? "" : label.toLowerCase(Locale.ROOT);
		return value.contains("knowledge");
	}

	private static String text(String value) {
		return value == null ? "" : value.trim();
	}

	private static String nullToEmpty(String value) {
		return value == null ? "" : value;
	}
}
