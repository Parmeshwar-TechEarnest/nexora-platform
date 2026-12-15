package com.platform.payroll;

import com.platform.applications.PublishPackageRequest;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;
import com.platform.domain.RowCondition;

import java.util.List;

public final class PayrollDelivery {

	private PayrollDelivery() {
	}

	public static PublishPackageRequest first() {
		return pack(
				"Pay periods plus earning and deduction definitions for pay runs.",
				List.of(),
				false
		);
	}

	public static PublishPackageRequest second() {
		return pack(
				"Generate payslips for a pay period from employee profiles.",
				List.of(new PublishPackageRequest.RelatedSpec("Payslips", "Payslip", "Pay period")),
				true
		);
	}

	private static PublishPackageRequest pack(
			String description,
			List<PublishPackageRequest.RelatedSpec> periodRelated,
			boolean withPayslip
	) {
		List<PublishPackageRequest.TableSpec> tables = new java.util.ArrayList<>(List.of(
				payPeriod(periodRelated),
				earningCode(),
				deductionCode()
		));
		List<PublishPackageRequest.BusinessRuleSpec> rules = new java.util.ArrayList<>(List.of(
				defaultPeriodStatus(),
				defaultEarningEnabled(),
				defaultDeductionEnabled()
		));
		if (withPayslip) {
			tables.add(payslip());
			rules.add(defaultPayslipStatus());
		}
		return new PublishPackageRequest(
				"PAYR",
				"Payroll engine",
				description,
				tables,
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				rules
		);
	}

	private static PublishPackageRequest.TableSpec payPeriod(List<PublishPackageRequest.RelatedSpec> related) {
		return new PublishPackageRequest.TableSpec(
				"Pay period",
				false,
				null,
				"Payroll",
				List.of(
						text("Name", true),
						date("Start date", true),
						date("End date", true),
						date("Pay date", true),
						choice("Status", true, List.of("Open", "Closed")),
						text("Notes", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Period",
						List.of("Name", "Start date", "End date", "Pay date", "Status", "Notes")
				)),
				new PublishPackageRequest.ListSpec(List.of("Name", "Start date", "End date", "Pay date", "Status"), "Start date", "DESC"),
				List.of(
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN"),
						allow(AccessOperation.READ, "HR_AGENT")
				),
				related
		);
	}

	private static PublishPackageRequest.TableSpec earningCode() {
		return new PublishPackageRequest.TableSpec(
				"Earning code",
				false,
				null,
				"Payroll",
				List.of(
						text("Code", true),
						text("Name", true),
						choice("Type", true, List.of("Regular", "Overtime", "Bonus", "Allowance")),
						choice("Enabled", true, List.of("Yes", "No")),
						number("Default amount", false),
						text("Notes", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Earning",
						List.of("Code", "Name", "Type", "Enabled", "Default amount", "Notes")
				)),
				new PublishPackageRequest.ListSpec(List.of("Code", "Name", "Type", "Enabled", "Default amount"), "Code", "ASC"),
				List.of(
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN"),
						allow(AccessOperation.READ, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec deductionCode() {
		return new PublishPackageRequest.TableSpec(
				"Deduction code",
				false,
				null,
				"Payroll",
				List.of(
						text("Code", true),
						text("Name", true),
						choice("Type", true, List.of("Tax", "Benefit", "Other")),
						choice("Enabled", true, List.of("Yes", "No")),
						number("Default amount", false),
						text("Notes", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Deduction",
						List.of("Code", "Name", "Type", "Enabled", "Default amount", "Notes")
				)),
				new PublishPackageRequest.ListSpec(List.of("Code", "Name", "Type", "Enabled", "Default amount"), "Code", "ASC"),
				List.of(
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN"),
						allow(AccessOperation.READ, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec payslip() {
		return new PublishPackageRequest.TableSpec(
				"Payslip",
				true,
				"PSL",
				"Payroll",
				List.of(
						reference("Pay period", "Pay period"),
						number("Gross amount", true),
						number("Deduction amount", true),
						number("Net amount", true),
						choice("Status", true, List.of("Draft", "Issued")),
						text("Job", false),
						text("Department", false)
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Payslip",
						List.of(
								"Number",
								"Opened for",
								"Short description",
								"Pay period",
								"Gross amount",
								"Deduction amount",
								"Net amount",
								"Status",
								"Job",
								"Department",
								"State"
						)
				)),
				new PublishPackageRequest.ListSpec(
						List.of("Number", "Opened for", "Short description", "Gross amount", "Net amount", "Status"),
						"Number",
						"DESC"
				),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.CREATE, "ADMIN"),
						allow(AccessOperation.READ, "ADMIN"),
						allow(AccessOperation.WRITE, "ADMIN"),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultPeriodStatus() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default pay period status",
				"Pay period",
				"Status",
				"",
				"Status",
				"Open",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultEarningEnabled() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default earning enabled",
				"Earning code",
				"Enabled",
				"",
				"Enabled",
				"Yes",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultDeductionEnabled() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default deduction enabled",
				"Deduction code",
				"Enabled",
				"",
				"Enabled",
				"Yes",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultPayslipStatus() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default payslip status",
				"Payslip",
				"Status",
				"",
				"Status",
				"Issued",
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

	private static PublishPackageRequest.FieldSpec date(String label, boolean required) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.DATE, required, null, null, null);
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

	private static PublishPackageRequest.RuleSpec row(AccessOperation operation, String role, RowCondition condition) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.ALLOW, AccessSubject.ROLE, role, null, null, condition);
	}

}
