package com.platform.portal;

import com.platform.applications.PublishPackageRequest;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;

import java.util.List;

public final class EmployeeCenterDelivery {

	private EmployeeCenterDelivery() {
	}

	public static PublishPackageRequest first() {
		return pack("Configurable Employee Center pages and sections.");
	}

	public static PublishPackageRequest second() {
		return pack("Portal pages use Published instead of reserved Active.");
	}

	private static PublishPackageRequest pack(String description) {
		return new PublishPackageRequest(
				"ECENT",
				"Employee Center",
				description,
				List.of(page(), section()),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(defaultActivePage(), defaultActiveSection(), defaultSortPage(), defaultSortSection())
		);
	}

	private static PublishPackageRequest.TableSpec page() {
		return new PublishPackageRequest.TableSpec(
				"Portal page",
				false,
				null,
				"Portal",
				List.of(
						text("Title", true),
						text("Slug", true),
						text("Nav label", true),
						choice("Published", false, List.of("Yes", "No")),
						number("Sort order", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Page",
						List.of("Title", "Slug", "Nav label", "Published", "Sort order")
				)),
				new PublishPackageRequest.ListSpec(List.of("Title", "Slug", "Nav label", "Published", "Sort order"), "Sort order", "ASC"),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN")
				),
				List.of(new PublishPackageRequest.RelatedSpec("Sections", "Portal section", "Page"))
		);
	}

	private static PublishPackageRequest.TableSpec section() {
		return new PublishPackageRequest.TableSpec(
				"Portal section",
				false,
				null,
				"Portal",
				List.of(
						reference("Page", "Portal page"),
						choice("Kind", true, List.of("Topics", "Catalog", "Knowledge", "My HR", "Announcement")),
						text("Title", false),
						text("Body", false),
						choice("Published", false, List.of("Yes", "No")),
						number("Sort order", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Section",
						List.of("Page", "Kind", "Title", "Body", "Published", "Sort order")
				)),
				new PublishPackageRequest.ListSpec(List.of("Kind", "Title", "Published", "Sort order", "Page"), "Sort order", "ASC"),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultActivePage() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default portal page published",
				"Portal page",
				"Published",
				"",
				"Published",
				"Yes",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultActiveSection() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default portal section published",
				"Portal section",
				"Published",
				"",
				"Published",
				"Yes",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultSortPage() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default portal page sort",
				"Portal page",
				"Sort order",
				"",
				"Sort order",
				"100",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultSortSection() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default portal section sort",
				"Portal section",
				"Sort order",
				"",
				"Sort order",
				"100",
				null,
				null
		);
	}

	private static PublishPackageRequest.FieldSpec text(String label, boolean required) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.TEXT, required, null, null, null);
	}

	private static PublishPackageRequest.FieldSpec number(String label, boolean required) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.NUMBER, required, null, null, null);
	}

	private static PublishPackageRequest.FieldSpec choice(String label, boolean required, List<String> choices) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.CHOICE, required, choices, null, null);
	}

	private static PublishPackageRequest.FieldSpec reference(String label, String table) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.REFERENCE, true, null, null, table);
	}

	private static PublishPackageRequest.RuleSpec allow(AccessOperation operation, String role) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.ALLOW, AccessSubject.ROLE, role, null, null, null);
	}

}
