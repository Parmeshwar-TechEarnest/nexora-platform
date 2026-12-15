package com.platform.portal;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.PlatformGroupRepository;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class PortalLayoutService {

	private final DataTableRepository tableRepository;
	private final RecordService recordService;
	private final PlatformGroupRepository groupRepository;

	public PortalLayoutService(
			DataTableRepository tableRepository,
			RecordService recordService,
			PlatformGroupRepository groupRepository
	) {
		this.tableRepository = tableRepository;
		this.recordService = recordService;
		this.groupRepository = groupRepository;
	}

	@Transactional(readOnly = true)
	public PortalLayoutResponse layout(PlatformPrincipal principal) {
		DataTable pages = find("Portal page", principal.getInstanceId());
		DataTable sections = find("Portal section", principal.getInstanceId());
		if (pages == null || sections == null) {
			return new PortalLayoutResponse(List.of());
		}
		Set<String> roles = principal.getRoles() == null ? Set.of() : principal.getRoles();
		Set<String> groups = new HashSet<>(groupRepository.findNamesForMember(principal.getUserId(), principal.getInstanceId()));
		List<RecordResponse> pageRows = new ArrayList<>(recordService.list(principal, pages.getId()));
		pageRows.sort(Comparator.comparingInt(row -> sortOrder(row.values().get("sort_order"))));
		List<RecordResponse> sectionRows = recordService.list(principal, sections.getId());
		List<PortalLayoutResponse.PageResponse> result = new ArrayList<>();
		for (RecordResponse page : pageRows) {
			if (!published(page.values().get("published"))) {
				continue;
			}
			if (!audienceAllows(page, roles, groups)) {
				continue;
			}
			String slug = text(page.values().get("slug"));
			if (slug.isBlank()) {
				continue;
			}
			List<PortalLayoutResponse.SectionResponse> pageSections = new ArrayList<>();
			for (RecordResponse section : sectionRows) {
				if (!page.id().toString().equals(section.values().getOrDefault("page", ""))) {
					continue;
				}
				if (!published(section.values().get("published"))) {
					continue;
				}
				if (!audienceAllows(section, roles, groups)) {
					continue;
				}
				String kind = text(section.values().get("kind"));
				if (kind.isBlank()) {
					continue;
				}
				pageSections.add(new PortalLayoutResponse.SectionResponse(
						section.id(),
						kind,
						text(section.values().get("title")),
						text(section.values().get("body")),
						sortOrder(section.values().get("sort_order"))
				));
			}
			pageSections.sort(Comparator.comparingInt(PortalLayoutResponse.SectionResponse::sortOrder));
			result.add(new PortalLayoutResponse.PageResponse(
					page.id(),
					text(page.values().get("title")),
					slug.toLowerCase(Locale.ROOT),
					text(page.values().get("nav_label")).isBlank() ? text(page.values().get("title")) : text(page.values().get("nav_label")),
					sortOrder(page.values().get("sort_order")),
					pageSections
			));
		}
		return new PortalLayoutResponse(result);
	}

	private DataTable find(String label, java.util.UUID instanceId) {
		for (DataTable table : tableRepository.findForInstance(instanceId)) {
			if (label.equals(table.getLabel())
					&& table.getApplication() != null
					&& "Employee Center".equals(table.getApplication().getName())) {
				return table;
			}
		}
		return null;
	}

	static boolean audienceAllows(RecordResponse row, Set<String> roles, Set<String> groupNamesLower) {
		String role = text(row.values().get("audience_role"));
		if (!role.isBlank()) {
			boolean matched = false;
			for (String code : roles) {
				if (role.equalsIgnoreCase(code)) {
					matched = true;
					break;
				}
			}
			if (!matched) {
				return false;
			}
		}
		String group = text(row.values().get("audience_group"));
		if (!group.isBlank() && !groupNamesLower.contains(group.toLowerCase(Locale.ROOT))) {
			return false;
		}
		return true;
	}

	private static boolean published(String value) {
		return value == null || value.isBlank() || "Yes".equalsIgnoreCase(value.trim());
	}

	private static int sortOrder(String raw) {
		if (raw == null || raw.isBlank()) {
			return 100;
		}
		try {
			return Integer.parseInt(raw.trim());
		} catch (NumberFormatException exception) {
			return 100;
		}
	}

	private static String text(String value) {
		return value == null ? "" : value.trim();
	}

}
