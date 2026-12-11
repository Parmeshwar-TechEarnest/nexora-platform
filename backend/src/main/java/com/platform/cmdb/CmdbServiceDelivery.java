package com.platform.cmdb;

import com.platform.applications.PublishPackageRequest;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;

import java.util.List;

public final class CmdbServiceDelivery {

	private CmdbServiceDelivery() {
	}

	public static PublishPackageRequest first() {
		return new PublishPackageRequest(
				"CMDB",
				"CMDB",
				"The service desk records a piece of equipment.",
				List.of(item(List.of())),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(assignDesk())
		);
	}

	public static PublishPackageRequest second() {
		return new PublishPackageRequest(
				"CMDB",
				"CMDB",
				"The service desk records a piece of equipment and links one item to another.",
				List.of(
						item(List.of(
								new PublishPackageRequest.RelatedSpec("Relationships", "Relationship", "From"),
								new PublishPackageRequest.RelatedSpec("Used by", "Relationship", "To")
						)),
						relationship()
				),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(assignDesk())
		);
	}

	private static PublishPackageRequest.TableSpec item(List<PublishPackageRequest.RelatedSpec> related) {
		return new PublishPackageRequest.TableSpec(
				"Configuration item",
				true,
				"CI",
				"Service Desk",
				List.of(text("Serial number", false), text("Model", false)),
				List.of(
						new PublishPackageRequest.SectionSpec("Equipment", List.of("Number", "State", "Short description", "Description", "Serial number", "Model")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Serial number", "Model", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				related
		);
	}

	private static PublishPackageRequest.TableSpec relationship() {
		return new PublishPackageRequest.TableSpec(
				"Relationship",
				false,
				null,
				"Service Desk",
				List.of(
						new PublishPackageRequest.FieldSpec("From", FieldType.REFERENCE, true, null, null, "Configuration item"),
						new PublishPackageRequest.FieldSpec("To", FieldType.REFERENCE, true, null, null, "Configuration item"),
						choice("Type", true, List.of("Runs on", "Connected to"))
				),
				List.of(new PublishPackageRequest.SectionSpec("Link", List.of("From", "To", "Type"))),
				new PublishPackageRequest.ListSpec(List.of("From", "To", "Type"), "Type", "ASC"),
				List.of(
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec assignDesk() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Assign the service desk",
				"Configuration item",
				"Assignment group",
				"",
				"Assignment group",
				"Service Desk",
				null,
				null
		);
	}

	private static PublishPackageRequest.FieldSpec text(String label, boolean required) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.TEXT, required, null, null, null);
	}

	private static PublishPackageRequest.FieldSpec choice(String label, boolean required, List<String> choices) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.CHOICE, required, choices, null, null);
	}

	private static PublishPackageRequest.RuleSpec allow(AccessOperation operation, String role) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.ALLOW, AccessSubject.ROLE, role, null, null, null);
	}

}
