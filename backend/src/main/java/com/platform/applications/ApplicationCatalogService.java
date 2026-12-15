package com.platform.applications;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.domain.ArtifactKind;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.InstalledApplication;
import com.platform.domain.InstalledApplicationRepository;
import com.platform.domain.PackageArtifactRepository;
import com.platform.domain.PackageUpgradeEvent;
import com.platform.domain.PackageUpgradeEventRepository;
import com.platform.domain.PackageVersion;
import com.platform.domain.PackageVersionRepository;
import com.platform.domain.ClientSubscriptionRepository;
import com.platform.hr.HrsdInstaller;
import com.platform.records.RecordService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ApplicationCatalogService {

	private final InstalledApplicationRepository installedRepository;
	private final CustomerInstanceRepository instanceRepository;
	private final ClientSubscriptionRepository subscriptionRepository;
	private final PackageVersionRepository versionRepository;
	private final PackageArtifactRepository artifactRepository;
	private final HrsdInstaller hrsdInstaller;
	private final PackageInstaller packageInstaller;
	private final DataTableRepository tableRepository;
	private final RecordService recordService;
	private final PackageUpgradeEventRepository upgradeEvents;
	private final CatalogService catalogService;

	public ApplicationCatalogService(
			InstalledApplicationRepository installedRepository,
			CustomerInstanceRepository instanceRepository,
			ClientSubscriptionRepository subscriptionRepository,
			PackageVersionRepository versionRepository,
			PackageArtifactRepository artifactRepository,
			HrsdInstaller hrsdInstaller,
			PackageInstaller packageInstaller,
			DataTableRepository tableRepository,
			RecordService recordService,
			PackageUpgradeEventRepository upgradeEvents,
			CatalogService catalogService
	) {
		this.installedRepository = installedRepository;
		this.instanceRepository = instanceRepository;
		this.subscriptionRepository = subscriptionRepository;
		this.versionRepository = versionRepository;
		this.artifactRepository = artifactRepository;
		this.hrsdInstaller = hrsdInstaller;
		this.packageInstaller = packageInstaller;
		this.tableRepository = tableRepository;
		this.recordService = recordService;
		this.upgradeEvents = upgradeEvents;
		this.catalogService = catalogService;
	}

	@Transactional(readOnly = true)
	public List<ApplicationResponse> list(PlatformPrincipal principal) {
		CustomerInstance instance = instance(principal);
		Set<String> installed = installedCodes(principal.getInstanceId());
		Set<String> licensed = licensedCodes(principal.getInstanceId());
		Map<String, PackageVersion> latest = latestVersions(instance);
		boolean admin = "ADMIN".equals(principal.getRole());
		List<ApplicationResponse> responses = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (ProductApplication application : ProductApplication.values()) {
			seen.add(application.name());
			boolean isInstalled = installed.contains(application.name());
			if (!admin && (!licensed.contains(application.name()) || !visible(principal, application.name(), isInstalled))) {
				continue;
			}
			PackageVersion published = latest.get(application.name());
			responses.add(response(
					application.name(),
					application.displayName(),
					application.description(),
					licensed.contains(application.name()),
					application.installable() || published != null,
					isInstalled,
					instance
			));
		}
		for (PackageVersion published : latest.values()) {
			if (seen.contains(published.getCode()) || !licensed.contains(published.getCode())) {
				continue;
			}
			boolean isInstalled = installed.contains(published.getCode());
			if (!admin && !visible(principal, published.getCode(), isInstalled)) {
				continue;
			}
			responses.add(response(
					published.getCode(),
					published.getName(),
					published.getDescription(),
					true,
					true,
					isInstalled,
					instance
			));
		}
		return responses;
	}

	@Transactional
	public ApplicationResponse install(PlatformPrincipal principal, String requested) {
		if (!"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the client admin can install an application");
		}
		String code = requested.trim().toUpperCase();
		CustomerInstance instance = instance(principal);
		Resolved resolved = resolve(code, instance);
		if (!licensedCodes(principal.getInstanceId()).contains(code)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, resolved.name() + " is not included in the subscription");
		}
		if (installedRepository.existsByInstanceIdAndCode(principal.getInstanceId(), code)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, resolved.name() + " is already installed");
		}
		InstalledApplication installed = new InstalledApplication();
		installed.setId(UUID.randomUUID());
		installed.setInstance(instance);
		installed.setCode(code);
		installed.setInstalledAt(Instant.now());
		if (resolved.latest() != null) {
			installed.setVersionNumber(resolved.latest().getVersionNumber());
			installedRepository.save(installed);
			packageInstaller.apply(principal, instance, resolved.latest());
			recordUpgrade(principal, instance, code, 0, resolved.latest().getVersionNumber(), resolved.latest().getReleaseTrack());
			if ("HRSD".equals(code)) {
				seedCenters(principal);
				seedTemplates(principal);
				seedKnowledge(principal);
			}
			if ("ECENT".equals(code)) {
				seedPortal(principal);
			}
			if ("HRIS".equals(code)) {
				seedHris(principal);
			}
			if ("PAYR".equals(code)) {
				seedPayroll(principal);
			}
		} else if (resolved.known() != null && resolved.known().installable()) {
			installed.setVersionNumber(0);
			installedRepository.save(installed);
			hrsdInstaller.provision(instance);
			recordUpgrade(principal, instance, code, 0, 0, ReleaseTrack.normalize(instance.getReleaseTrack()));
		} else if (resolved.known() != null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, resolved.name() + " is not available to install yet");
		} else {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown application");
		}
		return response(code, resolved.name(), resolved.description(), true, true, true, instance);
	}

	@Transactional
	public ApplicationResponse upgrade(PlatformPrincipal principal, String requested) {
		if (!"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the client admin can install an application");
		}
		CustomerInstance instance = instance(principal);
		String code = requested.trim().toUpperCase();
		if (!licensedCodes(principal.getInstanceId()).contains(code)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, resolve(code, instance).name() + " is not included in the subscription");
		}
		InstalledApplication installed = installedRepository.findByInstanceIdAndCode(principal.getInstanceId(), code)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Install the application first"));
		if (installed.getVersionNumber() < 1) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This application is not installed from a package");
		}
		Set<String> tracks = ReleaseTrack.allowedForInstance(instance.getReleaseTrack());
		List<PackageVersion> newer = versionRepository.findByCodeOrderByVersionNumberAsc(code).stream()
				.filter(version -> version.getVersionNumber() > installed.getVersionNumber())
				.filter(version -> tracks.contains(trackOf(version)))
				.toList();
		if (newer.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This version is already installed");
		}
		int from = installed.getVersionNumber();
		for (PackageVersion version : newer) {
			packageInstaller.apply(principal, instance, version);
		}
		PackageVersion last = newer.get(newer.size() - 1);
		installed.setVersionNumber(last.getVersionNumber());
		installedRepository.save(installed);
		recordUpgrade(principal, instance, code, from, last.getVersionNumber(), trackOf(last));
		if ("HRSD".equals(code)) {
			seedCenters(principal);
			seedTemplates(principal);
			seedKnowledge(principal);
		}
		if ("ECENT".equals(code)) {
			seedPortal(principal);
		}
		if ("HRIS".equals(code)) {
			seedHris(principal);
		}
		if ("PAYR".equals(code)) {
			seedPayroll(principal);
		}
		Resolved resolved = resolve(code, instance);
		return response(code, resolved.name(), resolved.description(), true, true, true, instance);
	}

	@Transactional(readOnly = true)
	public List<UpgradeEventResponse> upgradeHistory(PlatformPrincipal principal) {
		if (!"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can open upgrade history");
		}
		return upgradeEvents.findByInstanceIdOrderByCreatedAtDesc(principal.getInstanceId()).stream()
				.map(event -> new UpgradeEventResponse(
						event.getId(),
						event.getApplicationCode(),
						event.getFromVersion(),
						event.getToVersion(),
						event.getReleaseTrack(),
						event.getCreatedAt()
				))
				.toList();
	}

	@Transactional(readOnly = true)
	public PackageContentsResponse contents(PlatformPrincipal principal, String requested) {
		String code = requested.trim().toUpperCase();
		CustomerInstance instance = instance(principal);
		InstalledApplication installed = installedRepository.findByInstanceIdAndCode(principal.getInstanceId(), code)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
		if (!licensedCodes(principal.getInstanceId()).contains(code)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, resolve(code, instance).name() + " is not included in the subscription");
		}
		if (!"ADMIN".equals(principal.getRole()) && !visible(principal, code, true)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found");
		}
		List<PackageContentsResponse.ItemResponse> catalogItems = new ArrayList<>();
		List<PackageContentsResponse.ItemResponse> flows = new ArrayList<>();
		List<PackageContentsResponse.ItemResponse> notifications = new ArrayList<>();
		List<PackageContentsResponse.ItemResponse> slas = new ArrayList<>();
		for (var artifact : artifactRepository.findByInstanceIdAndApplicationCodeOrderByCreatedAtAsc(principal.getInstanceId(), code)) {
			PackageContentsResponse.ItemResponse item = new PackageContentsResponse.ItemResponse(artifact.getName(), artifact.getDetail());
			if (artifact.getKind() == ArtifactKind.CATALOG_ITEM) {
				catalogItems.add(item);
			} else if (artifact.getKind() == ArtifactKind.FLOW) {
				flows.add(item);
			} else if (artifact.getKind() == ArtifactKind.NOTIFICATION) {
				notifications.add(item);
			} else if (artifact.getKind() == ArtifactKind.SLA) {
				slas.add(item);
			}
		}
		return new PackageContentsResponse(code, installed.getVersionNumber(), catalogItems, flows, notifications, slas);
	}

	private boolean visible(PlatformPrincipal principal, String code, boolean installed) {
		if (!installed) {
			return false;
		}
		InstalledApplication row = installedRepository.findByInstanceIdAndCode(principal.getInstanceId(), code).orElse(null);
		if (row == null || row.getVersionNumber() < 1) {
			return true;
		}
		return versionRepository.findByCodeAndVersionNumber(code, row.getVersionNumber())
				.map(version -> {
					List<String> roles = packageInstaller.roleCodes(version);
					return roles.isEmpty() || principal.getRoles().stream().anyMatch(roles::contains);
				})
				.orElse(true);
	}

	private ApplicationResponse response(
			String code,
			String name,
			String description,
			boolean licensed,
			boolean installable,
			boolean installed,
			CustomerInstance instance
	) {
		int version = installedRepository.findByInstanceIdAndCode(instance.getId(), code)
				.map(InstalledApplication::getVersionNumber)
				.orElse(0);
		int latest = latestOnTrack(code, instance)
				.map(PackageVersion::getVersionNumber)
				.orElse(0);
		return new ApplicationResponse(code, name, description, licensed, installable, installed, version, latest);
	}

	private Resolved resolve(String code, CustomerInstance instance) {
		PackageVersion latest = latestOnTrack(code, instance).orElse(null);
		ProductApplication known = null;
		try {
			known = ProductApplication.fromCode(code);
		} catch (ResponseStatusException exception) {
			known = null;
		}
		if (known == null && latest == null && versionRepository.findFirstByCodeOrderByVersionNumberDesc(code).isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown application");
		}
		if (known == null && latest == null) {
			PackageVersion any = versionRepository.findFirstByCodeOrderByVersionNumberDesc(code).orElse(null);
			String name = any != null ? any.getName() : code;
			String description = any != null ? any.getDescription() : "";
			return new Resolved(null, null, name, description);
		}
		String name = latest != null ? latest.getName() : known.displayName();
		String description = latest != null ? latest.getDescription() : known.description();
		return new Resolved(known, latest, name, description);
	}

	private void recordUpgrade(
			PlatformPrincipal principal,
			CustomerInstance instance,
			String code,
			int fromVersion,
			int toVersion,
			String track
	) {
		PackageUpgradeEvent event = new PackageUpgradeEvent();
		event.setId(UUID.randomUUID());
		event.setInstanceId(instance.getId());
		event.setApplicationCode(code);
		event.setFromVersion(fromVersion);
		event.setToVersion(toVersion);
		event.setReleaseTrack(ReleaseTrack.normalize(track));
		event.setCreatedBy(principal.getUserId());
		event.setCreatedAt(Instant.now());
		upgradeEvents.save(event);
	}

	private java.util.Optional<PackageVersion> latestOnTrack(String code, CustomerInstance instance) {
		Set<String> tracks = ReleaseTrack.allowedForInstance(instance.getReleaseTrack());
		PackageVersion latest = null;
		for (PackageVersion version : versionRepository.findByCodeOrderByVersionNumberAsc(code)) {
			if (tracks.contains(trackOf(version))) {
				latest = version;
			}
		}
		return java.util.Optional.ofNullable(latest);
	}

	private static String trackOf(PackageVersion version) {
		return version.getReleaseTrack() == null || version.getReleaseTrack().isBlank()
				? ReleaseTrack.STABLE
				: version.getReleaseTrack();
	}

	private void seedCenters(PlatformPrincipal principal) {
		DataTable center = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "Center".equals(table.getLabel()) && "HR Service Delivery".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		if (center == null || !recordService.list(principal, center.getId()).isEmpty()) {
			return;
		}
		recordService.createGenerated(principal, center.getId(), Map.of(
				"name", "General",
				"description", "Employment letters, personal data, and onboarding."
		));
		recordService.createGenerated(principal, center.getId(), Map.of(
				"name", "Payroll",
				"description", "Pay, tax, and payslips."
		));
		recordService.createGenerated(principal, center.getId(), Map.of(
				"name", "Employee relations",
				"description", "Confidential concerns."
		));
	}

	private void seedTemplates(PlatformPrincipal principal) {
		DataTable documents = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "Generated document".equals(table.getLabel()) && "HR Service Delivery".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		if (documents != null) {
			catalogService.ensureFieldChoices(documents.getId(), "issue_status", List.of(
					"Draft",
					"Pending approval",
					"Issued",
					"Sent for signature",
					"Signed"
			));
		}
		DataTable template = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "Document template".equals(table.getLabel()) && "HR Service Delivery".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		if (template == null) {
			return;
		}
		Set<String> present = new HashSet<>();
		for (var row : recordService.list(principal, template.getId())) {
			String name = row.values().get("name");
			if (name != null && !name.isBlank()) {
				present.add(name.trim().toLowerCase());
			}
		}
		for (String[] letter : List.of(
				new String[]{
						"Employment verification",
						"Employment verification for {Opened for}",
						"This confirms that {Opened for} works as {Job} in {Department}, starting {Start date}, at {Location}. Prepared for case {Number}."
				},
				new String[]{
						"Offer",
						"Offer for {Opened for}",
						"{Opened for} is offered the job of {Job} in {Department}, starting {Start date}, at {Location}. Manager: {Manager}."
				},
				new String[]{
						"Experience letter",
						"Experience letter for {Opened for}",
						"{Opened for} has worked as {Job} in {Department} since {Start date}. This letter belongs to case {Number}."
				},
				new String[]{
						"Relieving letter",
						"Relieving letter for {Opened for}",
						"This confirms that {Opened for} is relieved from duties as {Job} in {Department}. Last day and case reference: {Number}."
				},
				new String[]{
						"Salary structure summary",
						"Salary structure summary for {Opened for}",
						"Summary of pay structure for {Opened for} in {Job}, {Department}, at {Location}. Prepared for case {Number}. Figures are confirmed by payroll when issued."
				},
				new String[]{
						"No objection certificate",
						"No objection certificate for {Opened for}",
						"We have no objection to {Opened for} ({Job}, {Department}) pursuing the stated purpose. Prepared for case {Number}."
				}
		)) {
			if (present.contains(letter[0].toLowerCase())) {
				continue;
			}
			recordService.createGenerated(principal, template.getId(), Map.of(
					"name", letter[0],
					"subject", letter[1],
					"body", letter[2]
			));
		}
	}

	private void seedHris(PlatformPrincipal principal) {
		DataTable connectorTable = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "HRIS connector".equals(table.getLabel()) && "HRIS connectors".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		DataTable mapTable = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "HRIS field map".equals(table.getLabel()) && "HRIS connectors".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		if (connectorTable == null || mapTable == null) {
			return;
		}
		String stubId = null;
		String workdayId = null;
		for (var row : recordService.list(principal, connectorTable.getId())) {
			String name = row.values().getOrDefault("name", "");
			if ("Stub HRIS".equalsIgnoreCase(name)) {
				stubId = row.id().toString();
			}
			if ("Workday shell".equalsIgnoreCase(name)) {
				workdayId = row.id().toString();
			}
		}
		if (stubId == null) {
			var created = recordService.createGenerated(principal, connectorTable.getId(), Map.of(
					"name", "Stub HRIS",
					"provider", "Stub",
					"status", "Running",
					"notes", "Default inbound connector for API-key person sync."
			));
			stubId = created.id().toString();
		}
		if (workdayId == null) {
			var created = recordService.createGenerated(principal, connectorTable.getId(), Map.of(
					"name", "Workday shell",
					"provider", "Workday",
					"status", "Paused",
					"notes", "Named Workday adapter shell. Set Client id, Client secret, and Tenant, then set Status to Running."
			));
			workdayId = created.id().toString();
		}
		seedHrisMaps(principal, mapTable.getId(), stubId);
		seedHrisMaps(principal, mapTable.getId(), workdayId);
	}

	private void seedHrisMaps(PlatformPrincipal principal, UUID mapTableId, String connectorId) {
		Set<String> present = new HashSet<>();
		for (var row : recordService.list(principal, mapTableId)) {
			if (!connectorId.equals(row.values().getOrDefault("connector", ""))) {
				continue;
			}
			String source = row.values().getOrDefault("source_field", "");
			String target = row.values().getOrDefault("target_field", "");
			if (!source.isBlank() && !target.isBlank()) {
				present.add(source.trim().toLowerCase() + "|" + target.trim().toLowerCase());
			}
		}
		int order = 10;
		for (String[] map : List.of(
				new String[]{"email", "Person.email"},
				new String[]{"full_name", "Person.display_name"},
				new String[]{"username", "Person.username"},
				new String[]{"job", "Profile.job"},
				new String[]{"department", "Profile.department"},
				new String[]{"location", "Profile.location"},
				new String[]{"start_date", "Profile.start_date"}
		)) {
			String key = map[0].toLowerCase() + "|" + map[1].toLowerCase();
			if (present.contains(key)) {
				continue;
			}
			recordService.createGenerated(principal, mapTableId, Map.of(
					"connector", connectorId,
					"source_field", map[0],
					"target_field", map[1],
					"published", "Yes",
					"sort_order", Integer.toString(order)
			));
			order += 10;
			present.add(key);
		}
	}

	private void seedPayroll(PlatformPrincipal principal) {
		DataTable periodTable = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "Pay period".equals(table.getLabel()) && "Payroll engine".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		DataTable earningTable = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "Earning code".equals(table.getLabel()) && "Payroll engine".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		DataTable deductionTable = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "Deduction code".equals(table.getLabel()) && "Payroll engine".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		if (periodTable == null || earningTable == null || deductionTable == null) {
			return;
		}
		if (recordService.list(principal, periodTable.getId()).isEmpty()) {
			java.time.LocalDate today = java.time.LocalDate.now();
			java.time.LocalDate start = today.withDayOfMonth(1);
			java.time.LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
			recordService.createGenerated(principal, periodTable.getId(), Map.of(
					"name", start.getMonth().name().charAt(0) + start.getMonth().name().substring(1).toLowerCase() + " " + start.getYear(),
					"start_date", start.toString(),
					"end_date", end.toString(),
					"pay_date", end.toString(),
					"status", "Open",
					"notes", "Seeded open period"
			));
		}
		Set<String> earningCodes = new HashSet<>();
		for (var row : recordService.list(principal, earningTable.getId())) {
			String code = row.values().getOrDefault("code", "");
			if (!code.isBlank()) {
				earningCodes.add(code.trim().toUpperCase());
			}
		}
		for (String[] row : List.of(
				new String[]{"REG", "Regular pay", "Regular", "5000"},
				new String[]{"OT", "Overtime", "Overtime", "0"},
				new String[]{"BONUS", "Bonus", "Bonus", "0"}
		)) {
			if (earningCodes.contains(row[0])) {
				continue;
			}
			recordService.createGenerated(principal, earningTable.getId(), Map.of(
					"code", row[0],
					"name", row[1],
					"type", row[2],
					"enabled", "Yes",
					"default_amount", row[3]
			));
			earningCodes.add(row[0]);
		}
		Set<String> deductionCodes = new HashSet<>();
		for (var row : recordService.list(principal, deductionTable.getId())) {
			String code = row.values().getOrDefault("code", "");
			if (!code.isBlank()) {
				deductionCodes.add(code.trim().toUpperCase());
			}
		}
		for (String[] row : List.of(
				new String[]{"TAX", "Income tax", "Tax", "500"},
				new String[]{"HEALTH", "Health benefit", "Benefit", "0"}
		)) {
			if (deductionCodes.contains(row[0])) {
				continue;
			}
			recordService.createGenerated(principal, deductionTable.getId(), Map.of(
					"code", row[0],
					"name", row[1],
					"type", row[2],
					"enabled", "Yes",
					"default_amount", row[3]
			));
			deductionCodes.add(row[0]);
		}
	}

	private void seedPortal(PlatformPrincipal principal) {
		DataTable pageTable = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "Portal page".equals(table.getLabel()) && "Employee Center".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		DataTable sectionTable = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "Portal section".equals(table.getLabel()) && "Employee Center".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		if (pageTable == null || sectionTable == null) {
			return;
		}
		catalogService.ensureFieldChoices(sectionTable.getId(), "kind", List.of(
				"Topics",
				"Catalog",
				"Knowledge",
				"My HR",
				"Announcement",
				"Requests",
				"Approvals",
				"Notifications"
		));
		Map<String, String> pagesBySlug = new HashMap<>();
		for (var row : recordService.list(principal, pageTable.getId())) {
			String slug = row.values().get("slug");
			if (slug != null && !slug.isBlank()) {
				pagesBySlug.put(slug.trim().toLowerCase(), row.id().toString());
			}
		}
		if (!pagesBySlug.containsKey("home")) {
			var home = recordService.createGenerated(principal, pageTable.getId(), Map.of(
					"title", "Home",
					"slug", "home",
					"nav_label", "Home",
					"published", "Yes",
					"sort_order", "10"
			));
			pagesBySlug.put("home", home.id().toString());
		}
		if (!pagesBySlug.containsKey("my-hr")) {
			var myHr = recordService.createGenerated(principal, pageTable.getId(), Map.of(
					"title", "My HR",
					"slug", "my-hr",
					"nav_label", "My HR",
					"published", "Yes",
					"sort_order", "20"
			));
			pagesBySlug.put("my-hr", myHr.id().toString());
		}
		Set<String> sectionKeys = new HashSet<>();
		for (var row : recordService.list(principal, sectionTable.getId())) {
			String pageId = row.values().getOrDefault("page", "");
			String kind = row.values().getOrDefault("kind", "");
			if (!pageId.isBlank() && !kind.isBlank()) {
				sectionKeys.add(pageId + "|" + kind.trim().toLowerCase());
			}
		}
		String homeId = pagesBySlug.get("home");
		String myHrId = pagesBySlug.get("my-hr");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, homeId, "Topics", "Browse by topic", "10");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, homeId, "Catalog", "More services", "20");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, homeId, "Knowledge", "Help articles", "30");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, homeId, "Requests", "My requests", "110");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, homeId, "Approvals", "Approvals", "120");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, homeId, "Notifications", "Notifications", "130");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, myHrId, "My HR", "My HR", "10");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, myHrId, "Requests", "My requests", "110");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, myHrId, "Approvals", "Approvals", "120");
		seedPortalSection(principal, sectionTable.getId(), sectionKeys, myHrId, "Notifications", "Notifications", "130");
	}

	private void seedPortalSection(
			PlatformPrincipal principal,
			UUID sectionTableId,
			Set<String> present,
			String pageId,
			String kind,
			String title,
			String sortOrder
	) {
		if (pageId == null || pageId.isBlank()) {
			return;
		}
		String key = pageId + "|" + kind.toLowerCase();
		if (present.contains(key)) {
			return;
		}
		recordService.createGenerated(principal, sectionTableId, Map.of(
				"page", pageId,
				"kind", kind,
				"title", title,
				"published", "Yes",
				"sort_order", sortOrder
		));
		present.add(key);
	}

	private void seedKnowledge(PlatformPrincipal principal) {
		DataTable knowledge = tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> "HR knowledge".equals(table.getLabel()) && "HR Service Delivery".equals(table.getApplication().getName()))
				.findFirst()
				.orElse(null);
		if (knowledge == null) {
			return;
		}
		Set<String> present = new HashSet<>();
		for (var row : recordService.list(principal, knowledge.getId())) {
			String title = row.values().get("short_description");
			if (title != null && !title.isBlank()) {
				present.add(title.trim().toLowerCase());
			}
		}
		for (String[] article : List.of(
				new String[]{"Benefits", "How leave balances work", "Leave balances update after approved leave. Open Benefits question if a balance looks wrong."},
				new String[]{"Benefits", "Insurance enrollment basics", "New hires enroll during onboarding. Life events can reopen enrollment — use Personal data change or Benefits question."},
				new String[]{"Benefits", "Claiming a medical benefit", "Keep receipts and claim within the plan window. Payroll question can help if reimbursement is late."},
				new String[]{"Payroll", "When payslips are issued", "Payslips publish after each pay run. Use Payslip copy if you need a prior period."},
				new String[]{"Payroll", "Updating bank details", "Bank changes need verification before the next pay date. Use Bank details update from Payroll."},
				new String[]{"Payroll", "Understanding tax deductions", "Statutory deductions follow your declared tax setup. Ask Payroll question for a line-item explanation."},
				new String[]{"Life events", "Changing your personal details", "Name and address updates start from Personal data change or Name change so HR can confirm ID."},
				new String[]{"Life events", "Parental leave overview", "Request leave early so payroll and benefits can plan. Use Leave request under Life events."},
				new String[]{"Workplace", "Requesting employment verification", "HR prepares letters from Employment verification letter. Allow a few business days."},
				new String[]{"Workplace", "Raising a confidential concern", "Employee relations concerns stay confidential. Use Employee relations concern under Workplace."},
				new String[]{"Workplace", "Returning equipment", "List each asset and return date in Equipment return so facilities can schedule pickup."},
				new String[]{"Workplace", "Hybrid work expectations", "Follow your team's location policy. Ask Workplace or Benefits if allowances or badges need updating."}
		)) {
			if (present.contains(article[1].toLowerCase())) {
				continue;
			}
			recordService.createGenerated(principal, knowledge.getId(), Map.of(
					"topic", article[0],
					"short_description", article[1],
					"description", article[2],
					"published", "Yes"
			));
		}
	}

	private CustomerInstance instance(PlatformPrincipal principal) {
		return instanceRepository.findById(principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
	}

	private Map<String, PackageVersion> latestVersions(CustomerInstance instance) {
		Set<String> tracks = ReleaseTrack.allowedForInstance(instance.getReleaseTrack());
		Map<String, PackageVersion> latest = new HashMap<>();
		for (PackageVersion version : versionRepository.findAll()) {
			if (!tracks.contains(trackOf(version))) {
				continue;
			}
			PackageVersion current = latest.get(version.getCode());
			if (current == null || version.getVersionNumber() > current.getVersionNumber()) {
				latest.put(version.getCode(), version);
			}
		}
		return latest;
	}

	private Set<String> installedCodes(UUID instanceId) {
		Set<String> codes = new HashSet<>();
		for (InstalledApplication installed : installedRepository.findByInstanceId(instanceId)) {
			codes.add(installed.getCode());
		}
		return codes;
	}

	private Set<String> licensedCodes(UUID instanceId) {
		CustomerInstance instance = instanceRepository.findById(instanceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		if (instance.getClient() == null) {
			return Set.of();
		}
		return subscriptionRepository.findByClientId(instance.getClient().getId())
				.map(subscription -> Set.copyOf(subscription.getProducts()))
				.orElseGet(Set::of);
	}

	private record Resolved(ProductApplication known, PackageVersion latest, String name, String description) {
	}

}
