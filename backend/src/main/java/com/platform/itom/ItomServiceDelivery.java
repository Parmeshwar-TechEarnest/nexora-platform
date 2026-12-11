package com.platform.itom;

import com.platform.applications.PublishPackageRequest;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;

import java.util.List;

public final class ItomServiceDelivery {

	private ItomServiceDelivery() {
	}

	public static PublishPackageRequest first() {
		return new PublishPackageRequest(
				"ITOM",
				"IT Operations Management",
				"The service desk records that something happened to a piece of equipment.",
				List.of(event()),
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
				"ITOM",
				"IT Operations Management",
				"The service desk records that something happened to a piece of equipment and links the event to the configuration item.",
				List.of(eventLinked()),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(assignDesk())
		);
	}

	private static PublishPackageRequest.TableSpec event() {
		return new PublishPackageRequest.TableSpec(
				"Operational event",
				true,
				"EVT",
				"Service Desk",
				List.of(text("Equipment", true)),
				List.of(
						new PublishPackageRequest.SectionSpec("Event", List.of("Number", "State", "Short description", "Equipment")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Equipment", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec eventLinked() {
		return new PublishPackageRequest.TableSpec(
				"Operational event",
				true,
				"EVT",
				"Service Desk",
				List.of(text("Equipment", true), reference("Configuration item", false, "Configuration item")),
				List.of(
						new PublishPackageRequest.SectionSpec("Event", List.of("Number", "State", "Short description", "Equipment", "Configuration item")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Equipment", "Configuration item", "State"), "Number", "DESC"),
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
				"Operational event",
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

	private static PublishPackageRequest.FieldSpec reference(String label, boolean required, String table) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.REFERENCE, required, null, null, table);
	}

	private static PublishPackageRequest.RuleSpec allow(AccessOperation operation, String role) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.ALLOW, AccessSubject.ROLE, role, null, null, null);
	}

}
