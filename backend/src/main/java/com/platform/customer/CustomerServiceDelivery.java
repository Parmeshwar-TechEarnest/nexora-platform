package com.platform.customer;

import com.platform.applications.PublishPackageRequest;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;

import java.util.List;

public final class CustomerServiceDelivery {

	private CustomerServiceDelivery() {
	}

	public static PublishPackageRequest first() {
		return new PublishPackageRequest(
				"CUST",
				"Customer Service",
				"The service desk records a request from a customer.",
				List.of(customerCase()),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(assignDesk())
		);
	}

	private static PublishPackageRequest.TableSpec customerCase() {
		return new PublishPackageRequest.TableSpec(
				"Customer case",
				true,
				"CASE",
				"Service Desk",
				List.of(text("Customer", true)),
				List.of(
						new PublishPackageRequest.SectionSpec("Case", List.of("Number", "State", "Short description", "Customer")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Customer", "State"), "Number", "DESC"),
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
				"Customer case",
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

	private static PublishPackageRequest.RuleSpec allow(AccessOperation operation, String role) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.ALLOW, AccessSubject.ROLE, role, null, null, null);
	}

}
