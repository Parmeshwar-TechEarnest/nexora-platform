package com.platform.itam;

import com.platform.applications.PublishPackageRequest;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;

import java.util.List;

public final class ItamServiceDelivery {

	private ItamServiceDelivery() {
	}

	public static PublishPackageRequest first() {
		return new PublishPackageRequest(
				"ITAM",
				"IT Asset Management",
				"The service desk records a hardware asset.",
				List.of(asset()),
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
				"ITAM",
				"IT Asset Management",
				"The service desk records a hardware asset and a software asset.",
				List.of(asset(), software()),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(assignDesk(), assignSoftware())
		);
	}

	public static PublishPackageRequest third() {
		return new PublishPackageRequest(
				"ITAM",
				"IT Asset Management",
				"The service desk records a hardware asset and a software asset, and marks each one in use or retired.",
				List.of(assetWithLifecycle(), softwareWithLifecycle()),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(assignDesk(), assignSoftware())
		);
	}

	private static PublishPackageRequest.TableSpec asset() {
		return new PublishPackageRequest.TableSpec(
				"Hardware asset",
				true,
				"AST",
				"Service Desk",
				List.of(text("Asset tag", true), text("Serial number", false), text("Model", false)),
				List.of(
						new PublishPackageRequest.SectionSpec("Asset", List.of("Number", "State", "Short description", "Asset tag", "Serial number", "Model")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Asset tag", "Model", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec software() {
		return new PublishPackageRequest.TableSpec(
				"Software asset",
				true,
				"SFT",
				"Service Desk",
				List.of(text("Publisher", true), text("Version", false)),
				List.of(
						new PublishPackageRequest.SectionSpec("Software", List.of("Number", "State", "Short description", "Publisher", "Version")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Publisher", "Version", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec assetWithLifecycle() {
		return new PublishPackageRequest.TableSpec(
				"Hardware asset",
				true,
				"AST",
				"Service Desk",
				List.of(text("Asset tag", true), text("Serial number", false), text("Model", false), choice("Lifecycle", false, List.of("In use", "Retired"))),
				List.of(
						new PublishPackageRequest.SectionSpec("Asset", List.of("Number", "State", "Short description", "Asset tag", "Serial number", "Model", "Lifecycle")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Asset tag", "Model", "Lifecycle", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec softwareWithLifecycle() {
		return new PublishPackageRequest.TableSpec(
				"Software asset",
				true,
				"SFT",
				"Service Desk",
				List.of(text("Publisher", true), text("Version", false), choice("Lifecycle", false, List.of("In use", "Retired"))),
				List.of(
						new PublishPackageRequest.SectionSpec("Software", List.of("Number", "State", "Short description", "Publisher", "Version", "Lifecycle")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Publisher", "Version", "Lifecycle", "State"), "Number", "DESC"),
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
				"Hardware asset",
				"Assignment group",
				"",
				"Assignment group",
				"Service Desk",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec assignSoftware() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Assign the software to the service desk",
				"Software asset",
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
