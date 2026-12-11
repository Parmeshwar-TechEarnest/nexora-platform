package com.platform.hris;

import com.platform.applications.PublishPackageRequest;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;

import java.util.List;

public final class HrisDelivery {

	private HrisDelivery() {
	}

	public static PublishPackageRequest first() {
		return new PublishPackageRequest(
				"HRIS",
				"HRIS connectors",
				"Sync people and jobs from an external HRIS.",
				List.of(connector(), fieldMap(), personLink(), conflict()),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(
						defaultStatus(),
						defaultProvider(),
						defaultPublishedMap(),
						defaultConflictStatus()
				)
		);
	}

	private static PublishPackageRequest.TableSpec connector() {
		return new PublishPackageRequest.TableSpec(
				"HRIS connector",
				false,
				null,
				"HRIS",
				List.of(
						text("Name", true),
						choice("Provider", true, List.of("Stub", "Workday", "SAP", "SuccessFactors")),
						choice("Status", true, List.of("Running", "Paused")),
						text("Base URL", false),
						text("Notes", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Connector",
						List.of("Name", "Provider", "Status", "Base URL", "Notes")
				)),
				new PublishPackageRequest.ListSpec(List.of("Name", "Provider", "Status"), "Name", "ASC"),
				List.of(
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN"),
						allow(AccessOperation.READ, "HR_AGENT")
				),
				List.of(
						new PublishPackageRequest.RelatedSpec("Field maps", "HRIS field map", "Connector"),
						new PublishPackageRequest.RelatedSpec("Conflicts", "HRIS sync conflict", "Connector")
				)
		);
	}

	private static PublishPackageRequest.TableSpec fieldMap() {
		return new PublishPackageRequest.TableSpec(
				"HRIS field map",
				false,
				null,
				"HRIS",
				List.of(
						reference("Connector", "HRIS connector"),
						text("Source field", true),
						choice("Target field", true, List.of(
								"Person.display_name",
								"Person.email",
								"Person.username",
								"Profile.job",
								"Profile.department",
								"Profile.location",
								"Profile.start_date"
						)),
						choice("Published", false, List.of("Yes", "No")),
						number("Sort order", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Map",
						List.of("Connector", "Source field", "Target field", "Published", "Sort order")
				)),
				new PublishPackageRequest.ListSpec(List.of("Source field", "Target field", "Published", "Sort order", "Connector"), "Sort order", "ASC"),
				List.of(
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN"),
						allow(AccessOperation.READ, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec personLink() {
		return new PublishPackageRequest.TableSpec(
				"HRIS person link",
				false,
				null,
				"HRIS",
				List.of(
						reference("Connector", "HRIS connector"),
						text("External id", true),
						new PublishPackageRequest.FieldSpec("Person", FieldType.REFERENCE, true, null, null, "Person"),
						text("Last sync", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Link",
						List.of("Connector", "External id", "Person", "Last sync")
				)),
				new PublishPackageRequest.ListSpec(List.of("External id", "Person", "Last sync", "Connector"), "External id", "ASC"),
				List.of(
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN"),
						allow(AccessOperation.READ, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec conflict() {
		return new PublishPackageRequest.TableSpec(
				"HRIS sync conflict",
				false,
				null,
				"HRIS",
				List.of(
						reference("Connector", "HRIS connector"),
						text("External id", true),
						text("Field", true),
						text("Incoming value", false),
						text("Current value", false),
						choice("Status", true, List.of("Open", "Resolved")),
						text("Short description", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Conflict",
						List.of("Connector", "External id", "Field", "Incoming value", "Current value", "Status", "Short description")
				)),
				new PublishPackageRequest.ListSpec(List.of("External id", "Field", "Status", "Short description"), "External id", "ASC"),
				List.of(
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultStatus() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default HRIS connector status",
				"HRIS connector",
				"Status",
				"",
				"Status",
				"Running",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultProvider() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default HRIS provider",
				"HRIS connector",
				"Provider",
				"",
				"Provider",
				"Stub",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultPublishedMap() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default HRIS field map published",
				"HRIS field map",
				"Published",
				"",
				"Published",
				"Yes",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultConflictStatus() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default HRIS conflict status",
				"HRIS sync conflict",
				"Status",
				"",
				"Status",
				"Open",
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
