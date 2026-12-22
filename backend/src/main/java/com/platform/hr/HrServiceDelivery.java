package com.platform.hr;

import com.platform.applications.PublishPackageRequest;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;
import com.platform.domain.RowCondition;

import java.util.List;

public final class HrServiceDelivery {

	private HrServiceDelivery() {
	}

	public static PublishPackageRequest first() {
		return new PublishPackageRequest(
				"HRSD",
				"HR Service Delivery",
				"Employee requests, HR cases, and onboarding.",
				List.of(center(), hrCase()),
				List.of(),
				List.of(),
				List.of(opened()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalog()),
				List.of(confidential())
		);
	}

	public static PublishPackageRequest second() {
		return new PublishPackageRequest(
				"HRSD",
				"HR Service Delivery",
				"Employee requests, HR cases, profiles, and lifecycle events.",
				List.of(center(), hrCase(), profile(), lifecycle()),
				List.of(),
				List.of(),
				List.of(opened(), hire(), transfer(), leave(), offboarding()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalog()),
				List.of(confidential(), defaultCenter())
		);
	}

	public static PublishPackageRequest third() {
		return new PublishPackageRequest(
				"HRSD",
				"HR Service Delivery",
				"Employee requests, HR cases, profiles, lifecycle events, and letters.",
				List.of(center(), hrCase(List.of(letters())), profile(), lifecycle(), documentTemplate(), letter()),
				List.of(),
				List.of(),
				List.of(opened(), hire(), transfer(), leave(), offboarding()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalog()),
				List.of(confidential(), defaultCenter())
		);
	}

	public static PublishPackageRequest fourth() {
		return new PublishPackageRequest(
				"HRSD",
				"HR Service Delivery",
				"Employee requests, HR cases, profiles, lifecycle events, letters, and job history.",
				List.of(center(), hrCase(List.of(letters())), profileRecord(), lifecycleRecord(), history(), documentTemplate(), letter()),
				List.of(),
				List.of(),
				List.of(opened(), hireRecord(), transferRecord(), leaveRecord(), offboardingRecord()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalog()),
				List.of(confidential(), defaultCenter(), defaultStatus(), oneProfile())
		);
	}

	public static PublishPackageRequest fifth() {
		return new PublishPackageRequest(
				"HRSD",
				"HR Service Delivery",
				"Employee Center topics for Benefits, Payroll, Life events, and Workplace.",
				List.of(center(), hrCase(List.of(letters())), profileRecord(), lifecycleRecord(), history(), documentTemplate(), letter()),
				List.of(),
				List.of(),
				List.of(opened(), hireRecord(), transferRecord(), leaveRecord(), offboardingRecord()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalogWithTopics()),
				List.of(confidential(), defaultCenter(), defaultStatus(), oneProfile())
		);
	}

	public static PublishPackageRequest sixth() {
		return new PublishPackageRequest(
				"HRSD",
				"HR Service Delivery",
				"Expanded HR catalog for common employee requests across topics.",
				List.of(center(), hrCase(List.of(letters())), profileRecord(), lifecycleRecord(), history(), documentTemplate(), letter()),
				List.of(),
				List.of(),
				List.of(opened(), hireRecord(), transferRecord(), leaveRecord(), offboardingRecord()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalogDepth()),
				List.of(confidential(), defaultCenter(), defaultStatus(), oneProfile())
		);
	}

	public static PublishPackageRequest seventh() {
		return playbook("HR case playbook with intake, linked work, and resolution.", false);
	}

	public static PublishPackageRequest eighth() {
		return playbook("HR case playbook layouts shipped from the package on upgrade.", false);
	}

	public static PublishPackageRequest ninth() {
		return playbook("HR knowledge articles for Employee Center topics.", true);
	}

	public static PublishPackageRequest tenth() {
		return playbook("HR knowledge starter pack completes missing published articles.", true, false);
	}

	public static PublishPackageRequest eleventh() {
		return playbook("Hire journey pack with IT, payroll, facilities, and manager checklist tasks.", true, true);
	}

	public static PublishPackageRequest twelfth() {
		return journeyPack(
				"Transfer, leave, and offboarding journeys; catalog lifecycle entry; letter pack with approval.",
				letterIssued()
		);
	}

	public static PublishPackageRequest thirteenth() {
		return journeyPack(
				"E-sign statuses and envelope fields on generated letters.",
				letterEsign()
		);
	}

	private static PublishPackageRequest playbook(String description, boolean withKnowledge) {
		return playbook(description, withKnowledge, false);
	}

	private static PublishPackageRequest playbook(String description, boolean withKnowledge, boolean hireJourney) {
		List<PublishPackageRequest.TableSpec> tables = new java.util.ArrayList<>(List.of(
				center(),
				profileRecord(),
				lifecycleRecord(),
				history(),
				documentTemplate(),
				hrCasePlaybook(List.of(letters())),
				letter()
		));
		if (withKnowledge) {
			tables.add(knowledge());
		}
		List<PublishPackageRequest.BusinessRuleSpec> rules = new java.util.ArrayList<>(List.of(
				confidential(),
				defaultCenter(),
				defaultStatus(),
				oneProfile()
		));
		if (withKnowledge) {
			rules.add(assignKnowledge());
			rules.add(keepKnowledgePrivate());
		}
		return new PublishPackageRequest(
				"HRSD",
				"HR Service Delivery",
				description,
				tables,
				List.of(),
				List.of(),
				List.of(
						opened(),
						hireJourney ? hireJourney() : hireRecord(),
						transferRecord(),
						leaveRecord(),
						offboardingRecord()
				),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalogDepth()),
				rules
		);
	}

	private static PublishPackageRequest journeyPack(String description, PublishPackageRequest.TableSpec letterTable) {
		List<PublishPackageRequest.BusinessRuleSpec> rules = new java.util.ArrayList<>(List.of(
				confidential(),
				defaultCenter(),
				defaultStatus(),
				oneProfile(),
				assignKnowledge(),
				keepKnowledgePrivate(),
				defaultIssueStatus(),
				eventFromDescription("Start leave journey", "Leave"),
				eventFromDescription("Start transfer journey", "Transfer"),
				eventFromDescription("Start offboarding journey", "Offboarding")
		));
		return new PublishPackageRequest(
				"HRSD",
				"HR Service Delivery",
				description,
				List.of(
						center(),
						profileRecord(),
						lifecycleJourney(),
						history(),
						documentTemplate(),
						hrCasePlaybook(List.of(letters())),
						letterTable,
						knowledge()
				),
				List.of(),
				List.of(),
				List.of(
						opened(),
						hireJourney(),
						transferJourney(),
						leaveJourney(),
						offboardingJourney(),
						letterApproval()
				),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalogJourneys()),
				rules
		);
	}

	private static PublishPackageRequest.TableSpec knowledge() {
		return new PublishPackageRequest.TableSpec(
				"HR knowledge",
				true,
				"HRK",
				"HR General",
				List.of(
						choice("Topic", true, List.of("Benefits", "Payroll", "Life events", "Workplace")),
						choice("Published", false, List.of("No", "Yes"))
				),
				List.of(
						new PublishPackageRequest.SectionSpec(
								"Article",
								List.of("Number", "State", "Topic", "Published", "Short description", "Description")
						),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Topic", "Published", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT"),
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.PUBLISHED),
						denyField(AccessOperation.READ, "EMPLOYEE", "Work notes"),
						denyField(AccessOperation.WRITE, "EMPLOYEE", "Work notes")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec assignKnowledge() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Assign the HR article",
				"HR knowledge",
				"Assignment group",
				"",
				"Assignment group",
				"HR General",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec keepKnowledgePrivate() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Keep an HR article private",
				"HR knowledge",
				"Published",
				"",
				"Published",
				"No",
				null,
				null
		);
	}

	private static PublishPackageRequest.TableSpec center() {
		return new PublishPackageRequest.TableSpec(
				"Center",
				false,
				null,
				"HR General",
				List.of(
						text("Name", true),
						text("Description", false)
				),
				List.of(new PublishPackageRequest.SectionSpec("Center", List.of("Name", "Description"))),
				new PublishPackageRequest.ListSpec(List.of("Name"), "Name", "ASC"),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec hrCase() {
		return hrCase(List.of());
	}

	private static PublishPackageRequest.RelatedSpec letters() {
		return new PublishPackageRequest.RelatedSpec("Letters", "Generated document", "HR case");
	}

	private static PublishPackageRequest.TableSpec hrCase(List<PublishPackageRequest.RelatedSpec> related) {
		return new PublishPackageRequest.TableSpec(
				"HR case",
				true,
				"HRC",
				"HR General",
				List.of(
						choice("Center", true, List.of("General", "Payroll", "Employee relations")),
						new PublishPackageRequest.FieldSpec("Confidential", FieldType.BOOLEAN, false, null, null, null)
				),
				List.of(
						new PublishPackageRequest.SectionSpec("Case", List.of("Number", "State", "Center", "Confidential", "Short description", "Description")),
						new PublishPackageRequest.SectionSpec("People", List.of("Opened for", "Assignment group", "Assigned to", "Parent")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "State", "Center", "Opened for"), "Number", "DESC"),
				hrCaseAccess(),
				related
		);
	}

	private static PublishPackageRequest.TableSpec hrCasePlaybook(List<PublishPackageRequest.RelatedSpec> related) {
		return new PublishPackageRequest.TableSpec(
				"HR case",
				true,
				"HRC",
				"HR General",
				List.of(
						choice("Center", true, List.of("General", "Payroll", "Employee relations")),
						new PublishPackageRequest.FieldSpec("Confidential", FieldType.BOOLEAN, false, null, null, null),
						text("Intake notes", false),
						optionalReference("Lifecycle event", "Lifecycle event"),
						optionalReference("Catalog request", "Request"),
						choice("Resolution", false, List.of("Completed", "Information only", "Duplicate", "Withdrawn", "Referred")),
						text("Resolution notes", false)
				),
				List.of(
						new PublishPackageRequest.SectionSpec("Intake", List.of("Number", "State", "Center", "Confidential", "Short description", "Description", "Intake notes")),
						new PublishPackageRequest.SectionSpec("People", List.of("Opened for", "Assignment group", "Assigned to", "Parent")),
						new PublishPackageRequest.SectionSpec("Links", List.of("Lifecycle event", "Catalog request")),
						new PublishPackageRequest.SectionSpec("Resolution", List.of("Resolution", "Resolution notes")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(
						List.of("Number", "Short description", "State", "Center", "Confidential", "Opened for", "Assigned to"),
						"Number",
						"DESC"
				),
				List.of(
						allow(AccessOperation.CREATE, "EMPLOYEE"),
						row(AccessOperation.CREATE, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.WRITE, "EMPLOYEE"),
						row(AccessOperation.WRITE, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						denyField(AccessOperation.WRITE, "EMPLOYEE", "State"),
						denyField(AccessOperation.WRITE, "EMPLOYEE", "Work notes"),
						denyField(AccessOperation.READ, "EMPLOYEE", "Work notes"),
						denyField(AccessOperation.WRITE, "EMPLOYEE", "Intake notes"),
						denyField(AccessOperation.WRITE, "EMPLOYEE", "Resolution"),
						denyField(AccessOperation.WRITE, "EMPLOYEE", "Resolution notes"),
						denyField(AccessOperation.WRITE, "EMPLOYEE", "Lifecycle event"),
						denyField(AccessOperation.WRITE, "EMPLOYEE", "Catalog request"),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				related
		);
	}

	private static List<PublishPackageRequest.RuleSpec> hrCaseAccess() {
		return List.of(
				allow(AccessOperation.CREATE, "EMPLOYEE"),
				row(AccessOperation.CREATE, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
				allow(AccessOperation.READ, "EMPLOYEE"),
				row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
				allow(AccessOperation.WRITE, "EMPLOYEE"),
				row(AccessOperation.WRITE, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
				denyField(AccessOperation.WRITE, "EMPLOYEE", "State"),
				denyField(AccessOperation.WRITE, "EMPLOYEE", "Work notes"),
				denyField(AccessOperation.READ, "EMPLOYEE", "Work notes"),
				allow(AccessOperation.CREATE, "HR_AGENT"),
				allow(AccessOperation.READ, "HR_AGENT"),
				allow(AccessOperation.WRITE, "HR_AGENT")
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec confidential() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Mark employee relations confidential",
				"HR case",
				"Center",
				"Employee relations",
				"Confidential",
				"true",
				null,
				null
		);
	}

	private static PublishPackageRequest.NotificationSpec openedNotice() {
		return new PublishPackageRequest.NotificationSpec(
				"HR case opened",
				"Tell the person their case was opened",
				"HR case {Number} is open",
				"We opened {Short description} for you."
		);
	}

	private static PublishPackageRequest.FlowSpec opened() {
		return new PublishPackageRequest.FlowSpec(
				"Tell the person",
				"Notify the person named on the case",
				"HR case",
				"AFTER_INSERT",
				List.of(new PublishPackageRequest.StepSpec("NOTIFY", null, null, null, null, "HR case opened", "Opened for", null, null, null, null, null, null, null)),
				null,
				null
		);
	}

	private static PublishPackageRequest.TableSpec profile() {
		return new PublishPackageRequest.TableSpec(
				"Employee profile",
				true,
				"EMP",
				"HR General",
				List.of(
						text("Department", true),
						text("Job", true),
						text("Location", false),
						new PublishPackageRequest.FieldSpec("Start date", FieldType.DATE, true, null, null, null),
						text("Manager", false)
				),
				List.of(
						new PublishPackageRequest.SectionSpec("Profile", List.of("Number", "Opened for", "Short description", "Department", "Job", "Location", "Start date", "Manager")),
						new PublishPackageRequest.SectionSpec("Work", List.of("State", "Assignment group"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Department", "Job", "Start date"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec lifecycle() {
		return new PublishPackageRequest.TableSpec(
				"Lifecycle event",
				true,
				"LIFE",
				"HR General",
				List.of(choice("Event", true, List.of("Hire", "Transfer", "Leave", "Offboarding"))),
				List.of(new PublishPackageRequest.SectionSpec("Event", List.of("Number", "State", "Event", "Opened for", "Short description", "Description"))),
				new PublishPackageRequest.ListSpec(List.of("Number", "Event", "Short description", "Opened for", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec documentTemplate() {
		return new PublishPackageRequest.TableSpec(
				"Document template",
				false,
				null,
				"HR General",
				List.of(
						text("Name", true),
						text("Subject", true),
						text("Body", true)
				),
				List.of(new PublishPackageRequest.SectionSpec("Template", List.of("Name", "Subject", "Body"))),
				new PublishPackageRequest.ListSpec(List.of("Name"), "Name", "ASC"),
				List.of(
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec letter() {
		return new PublishPackageRequest.TableSpec(
				"Generated document",
				true,
				"DOC",
				"HR General",
				List.of(
						reference("Template", "Document template"),
						text("Subject", true),
						text("Body", true),
						reference("HR case", "HR case")
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Letter",
						List.of("Number", "Short description", "Subject", "Body", "Template", "HR case", "Opened for", "Opened by")
				)),
				new PublishPackageRequest.ListSpec(List.of("Number", "Subject", "Opened for"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						denyField(AccessOperation.READ, "EMPLOYEE", "Template"),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec letterIssued() {
		return letterTable(
				List.of(
						reference("Template", "Document template"),
						text("Subject", true),
						text("Body", true),
						reference("HR case", "HR case"),
						choice("Issue status", false, List.of("Draft", "Pending approval", "Issued")),
						new PublishPackageRequest.FieldSpec("Approver", FieldType.REFERENCE, false, null, null, "Person")
				),
				List.of(
						"Number",
						"Short description",
						"Issue status",
						"Subject",
						"Body",
						"Template",
						"HR case",
						"Approver",
						"Opened for",
						"Opened by"
				),
				false
		);
	}

	private static PublishPackageRequest.TableSpec letterEsign() {
		return letterTable(
				List.of(
						reference("Template", "Document template"),
						text("Subject", true),
						text("Body", true),
						reference("HR case", "HR case"),
						choice("Issue status", false, List.of("Draft", "Pending approval", "Issued", "Sent for signature", "Signed")),
						new PublishPackageRequest.FieldSpec("Approver", FieldType.REFERENCE, false, null, null, "Person"),
						text("Provider", false),
						text("Envelope id", false)
				),
				List.of(
						"Number",
						"Short description",
						"Issue status",
						"Provider",
						"Envelope id",
						"Subject",
						"Body",
						"Template",
						"HR case",
						"Approver",
						"Opened for",
						"Opened by"
				),
				true
		);
	}

	private static PublishPackageRequest.TableSpec letterTable(
			List<PublishPackageRequest.FieldSpec> fields,
			List<String> formFields,
			boolean withEsign
	) {
		List<PublishPackageRequest.RuleSpec> access = new java.util.ArrayList<>(List.of(
				allow(AccessOperation.READ, "EMPLOYEE"),
				row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
				denyField(AccessOperation.READ, "EMPLOYEE", "Template"),
				denyField(AccessOperation.WRITE, "EMPLOYEE", "Issue status"),
				denyField(AccessOperation.WRITE, "EMPLOYEE", "Approver"),
				allow(AccessOperation.CREATE, "HR_AGENT"),
				allow(AccessOperation.READ, "HR_AGENT"),
				allow(AccessOperation.WRITE, "HR_AGENT")
		));
		if (withEsign) {
			access.add(denyField(AccessOperation.WRITE, "EMPLOYEE", "Provider"));
			access.add(denyField(AccessOperation.WRITE, "EMPLOYEE", "Envelope id"));
		}
		return new PublishPackageRequest.TableSpec(
				"Generated document",
				true,
				"DOC",
				"HR General",
				fields,
				List.of(new PublishPackageRequest.SectionSpec("Letter", formFields)),
				new PublishPackageRequest.ListSpec(List.of("Number", "Subject", "Issue status", "Opened for"), "Number", "DESC"),
				access,
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec profileRecord() {
		return new PublishPackageRequest.TableSpec(
				"Employee profile",
				true,
				"EMP",
				"HR General",
				List.of(
						text("Department", true),
						text("Job", true),
						text("Location", false),
						new PublishPackageRequest.FieldSpec("Start date", FieldType.DATE, true, null, null, null),
						new PublishPackageRequest.FieldSpec("Manager", FieldType.REFERENCE, false, null, null, "Person"),
						choice("Status", true, List.of("Active", "On leave", "Offboarded"))
				),
				List.of(
						new PublishPackageRequest.SectionSpec("Profile", List.of("Number", "Opened for", "Short description", "Department", "Job", "Location", "Start date", "Manager", "Status")),
						new PublishPackageRequest.SectionSpec("Work", List.of("State", "Assignment group"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Department", "Job", "Status"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of(new PublishPackageRequest.RelatedSpec("Jobs", "Employment history", "Profile"))
		);
	}

	private static PublishPackageRequest.TableSpec lifecycleRecord() {
		return new PublishPackageRequest.TableSpec(
				"Lifecycle event",
				true,
				"LIFE",
				"HR General",
				List.of(
						choice("Event", true, List.of("Hire", "Transfer", "Leave", "Offboarding")),
						text("Job", false),
						text("Department", false),
						text("Location", false),
						new PublishPackageRequest.FieldSpec("Start date", FieldType.DATE, false, null, null, null)
				),
				List.of(new PublishPackageRequest.SectionSpec("Event", List.of("Number", "State", "Event", "Opened for", "Short description", "Description", "Job", "Department", "Location", "Start date"))),
				new PublishPackageRequest.ListSpec(List.of("Number", "Event", "Short description", "Opened for", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec lifecycleJourney() {
		return new PublishPackageRequest.TableSpec(
				"Lifecycle event",
				true,
				"LIFE",
				"HR General",
				List.of(
						choice("Event", true, List.of("Hire", "Transfer", "Leave", "Offboarding")),
						text("Job", false),
						text("Department", false),
						text("Location", false),
						new PublishPackageRequest.FieldSpec("Start date", FieldType.DATE, false, null, null, null),
						new PublishPackageRequest.FieldSpec("Manager", FieldType.REFERENCE, false, null, null, "Person")
				),
				List.of(new PublishPackageRequest.SectionSpec(
						"Event",
						List.of(
								"Number",
								"State",
								"Event",
								"Opened for",
								"Manager",
								"Short description",
								"Description",
								"Job",
								"Department",
								"Location",
								"Start date"
						)
				)),
				new PublishPackageRequest.ListSpec(List.of("Number", "Event", "Short description", "Opened for", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "EMPLOYEE"),
						row(AccessOperation.CREATE, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec history() {
		return new PublishPackageRequest.TableSpec(
				"Employment history",
				true,
				"JOB",
				"HR General",
				List.of(
						reference("Profile", "Employee profile"),
						text("Job", true),
						text("Department", true),
						text("Location", false),
						new PublishPackageRequest.FieldSpec("Start date", FieldType.DATE, true, null, null, null),
						new PublishPackageRequest.FieldSpec("End date", FieldType.DATE, false, null, null, null)
				),
				List.of(new PublishPackageRequest.SectionSpec("Job", List.of("Number", "Opened for", "Job", "Department", "Location", "Start date", "End date", "Profile"))),
				new PublishPackageRequest.ListSpec(List.of("Number", "Job", "Department", "Start date", "End date"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.OPENED_FOR_ME),
						allow(AccessOperation.CREATE, "HR_AGENT"),
						allow(AccessOperation.READ, "HR_AGENT"),
						allow(AccessOperation.WRITE, "HR_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultCenter() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default the center",
				"HR case",
				"Center",
				"",
				"Center",
				"General",
				null,
				null
		);
	}

	private static PublishPackageRequest.FlowSpec hire() {
		return eventFlow("Hire", List.of("Confirm the start date", "Set up payroll", "Prepare access", "Manager welcome"));
	}

	private static PublishPackageRequest.FlowSpec transfer() {
		return eventFlow("Transfer", List.of("Confirm the new job", "Update payroll", "Tell the manager"));
	}

	private static PublishPackageRequest.FlowSpec leave() {
		return eventFlow("Leave", List.of("Record the leave dates", "Arrange cover"));
	}

	private static PublishPackageRequest.FlowSpec offboarding() {
		return eventFlow("Offboarding", List.of("Collect equipment", "Close payroll", "Revoke access", "Exit conversation"));
	}

	private static PublishPackageRequest.FlowSpec hireRecord() {
		return recordFlow("Hire", List.of("Confirm the start date", "Set up payroll", "Prepare access", "Manager welcome"), List.of(
				setStatus("Active"),
				historyLine(false)
		));
	}

	private static PublishPackageRequest.FlowSpec hireJourney() {
		List<PublishPackageRequest.StepSpec> steps = new java.util.ArrayList<>();
		steps.add(task("Confirm start date and job offer", "HR General"));
		steps.add(task("Complete employee profile", "HR General"));
		steps.add(task("Enroll benefits", "HR General"));
		steps.add(task("Set up payroll and bank details", "HR Payroll"));
		steps.add(task("Provision IT access", "IT Onboarding"));
		steps.add(task("Issue laptop and accounts", "IT Onboarding"));
		steps.add(task("Prepare desk and badge", "Facilities"));
		steps.add(task("Manager welcome and goals", "HR General"));
		steps.add(task("Schedule orientation", "HR General"));
		steps.add(setStatus("Active"));
		steps.add(historyLine(false));
		return new PublishPackageRequest.FlowSpec(
				"Hire",
				"Open the hire journey checklist",
				"Lifecycle event",
				"AFTER_INSERT",
				steps,
				"Event",
				"Hire"
		);
	}

	private static PublishPackageRequest.FlowSpec transferJourney() {
		List<PublishPackageRequest.StepSpec> steps = new java.util.ArrayList<>();
		steps.add(task("Confirm new role and department", "HR General"));
		steps.add(task("Update employee profile for transfer", "HR General"));
		steps.add(task("Update payroll for transfer", "HR Payroll"));
		steps.add(task("Adjust IT access", "IT Onboarding"));
		steps.add(task("Facilities move or desk change", "Facilities"));
		steps.add(task("Notify current and new manager", "HR General"));
		steps.add(closeJob());
		steps.add(copyPosition());
		steps.add(historyLine(true));
		return new PublishPackageRequest.FlowSpec(
				"Transfer",
				"Open the transfer journey checklist",
				"Lifecycle event",
				"AFTER_INSERT",
				steps,
				"Event",
				"Transfer"
		);
	}

	private static PublishPackageRequest.FlowSpec leaveJourney() {
		List<PublishPackageRequest.StepSpec> steps = new java.util.ArrayList<>();
		steps.add(new PublishPackageRequest.StepSpec(
				"APPROVAL",
				"Manager",
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null
		));
		steps.add(task("Record leave dates and type", "HR General"));
		steps.add(task("Arrange cover while away", "HR General"));
		steps.add(task("Update benefits while on leave", "HR General"));
		steps.add(task("Pause payroll adjustments", "HR Payroll"));
		steps.add(setStatus("On leave"));
		return new PublishPackageRequest.FlowSpec(
				"Leave",
				"Approve leave then open the leave journey checklist",
				"Lifecycle event",
				"AFTER_INSERT",
				steps,
				"Event",
				"Leave"
		);
	}

	private static PublishPackageRequest.FlowSpec offboardingJourney() {
		List<PublishPackageRequest.StepSpec> steps = new java.util.ArrayList<>();
		steps.add(task("Collect equipment and badge", "Facilities"));
		steps.add(task("Revoke IT access and accounts", "IT Onboarding"));
		steps.add(task("Close payroll and final pay", "HR Payroll"));
		steps.add(task("Complete benefits exit", "HR General"));
		steps.add(task("Exit interview", "HR General"));
		steps.add(task("Prepare relieving letter", "HR General"));
		steps.add(closeJob());
		steps.add(setStatus("Offboarded"));
		return new PublishPackageRequest.FlowSpec(
				"Offboarding",
				"Open the offboarding journey checklist",
				"Lifecycle event",
				"AFTER_INSERT",
				steps,
				"Event",
				"Offboarding"
		);
	}

	private static PublishPackageRequest.FlowSpec letterApproval() {
		return new PublishPackageRequest.FlowSpec(
				"Issue letter",
				"Ask the approver then mark the letter issued",
				"Generated document",
				"AFTER_INSERT",
				List.of(
						new PublishPackageRequest.StepSpec(
								"APPROVAL",
								"Approver",
								null,
								null,
								null,
								null,
								null,
								null,
								null,
								null,
								null,
								null,
								null,
								null
						),
						setMatched(
								"Generated document",
								"Number",
								"Number",
								"Issue status",
								"Draft",
								false,
								true,
								List.of(assign("Issue status", "Issued"))
						)
				),
				null,
				null
		);
	}

	private static PublishPackageRequest.StepSpec task(String description, String group) {
		return new PublishPackageRequest.StepSpec(
				"TASK",
				null,
				"HR case",
				description,
				group,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null
		);
	}

	private static PublishPackageRequest.FlowSpec transferRecord() {
		return recordFlow("Transfer", List.of("Confirm the new job", "Update payroll", "Tell the manager"), List.of(
				closeJob(),
				copyPosition(),
				historyLine(true)
		));
	}

	private static PublishPackageRequest.FlowSpec leaveRecord() {
		return recordFlow("Leave", List.of("Record the leave dates", "Arrange cover"), List.of(setStatus("On leave")));
	}

	private static PublishPackageRequest.FlowSpec offboardingRecord() {
		return recordFlow("Offboarding", List.of("Collect equipment", "Close payroll", "Revoke access", "Exit conversation"), List.of(
				closeJob(),
				setStatus("Offboarded")
		));
	}

	private static PublishPackageRequest.FlowSpec recordFlow(String event, List<String> tasks, List<PublishPackageRequest.StepSpec> records) {
		List<PublishPackageRequest.StepSpec> steps = new java.util.ArrayList<>();
		steps.addAll(tasks.stream()
				.map(task -> new PublishPackageRequest.StepSpec("TASK", null, "HR case", task, "HR General", null, null, null, null, null, null, null, null, null))
				.toList());
		steps.addAll(records);
		return new PublishPackageRequest.FlowSpec(
				event,
				"Open the HR cases for " + event,
				"Lifecycle event",
				"AFTER_INSERT",
				steps,
				"Event",
				event
		);
	}

	private static PublishPackageRequest.StepSpec setStatus(String status) {
		return setStep("Employee profile", null, null, false, true, List.of(assign("Status", status)));
	}

	private static PublishPackageRequest.StepSpec closeJob() {
		return setStep("Employment history", "End date", "", false, true, List.of(assign("End date", "{Today}")));
	}

	private static PublishPackageRequest.StepSpec copyPosition() {
		return setStep("Employee profile", null, null, false, true, List.of(
				assign("Job", "{Job}|{Employee profile.Job}"),
				assign("Department", "{Department}|{Employee profile.Department}"),
				assign("Location", "{Location}|{Employee profile.Location}"),
				assign("Start date", "{Start date}|{Employee profile.Start date}")
		));
	}

	private static PublishPackageRequest.StepSpec historyLine(boolean onlyOpen) {
		return setStep(
				"Employment history",
				onlyOpen ? "End date" : null,
				onlyOpen ? "" : null,
				true,
				false,
				List.of(
						assign("Job", "{Job}|{Employee profile.Job}"),
						assign("Department", "{Department}|{Employee profile.Department}"),
						assign("Location", "{Location}|{Employee profile.Location}"),
						assign("Start date", "{Start date}|{Employee profile.Start date}"),
						assign("Profile", "{Employee profile.id}"),
						assign("Short description", "{Job}|{Employee profile.Job}")
				)
		);
	}

	private static PublishPackageRequest.StepSpec setStep(String table, String whenField, String whenValue, boolean createIfMissing, boolean updateExisting, List<PublishPackageRequest.Assignment> assignments) {
		return setMatched(table, "Opened for", "Opened for", whenField, whenValue, createIfMissing, updateExisting, assignments);
	}

	private static PublishPackageRequest.StepSpec setMatched(
			String table,
			String matchField,
			String matchFrom,
			String whenField,
			String whenValue,
			boolean createIfMissing,
			boolean updateExisting,
			List<PublishPackageRequest.Assignment> assignments
	) {
		return new PublishPackageRequest.StepSpec(
				"SET",
				null,
				table,
				null,
				null,
				null,
				null,
				matchField,
				matchFrom,
				whenField,
				whenValue,
				createIfMissing,
				updateExisting,
				assignments
		);
	}

	private static PublishPackageRequest.Assignment assign(String field, String value) {
		return new PublishPackageRequest.Assignment(field, value);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultStatus() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default the status",
				"Employee profile",
				"Status",
				"",
				"Status",
				"Active",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec defaultIssueStatus() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Default the letter issue status",
				"Generated document",
				"Issue status",
				"",
				"Issue status",
				"Draft",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec eventFromDescription(String description, String event) {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Set event for " + description,
				"Lifecycle event",
				"Short description",
				description,
				"Event",
				event,
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec oneProfile() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"One profile for each person",
				"Employee profile",
				null,
				null,
				null,
				null,
				"This person already has a profile",
				"Opened for"
		);
	}

	private static PublishPackageRequest.FlowSpec eventFlow(String event, List<String> tasks) {
		return new PublishPackageRequest.FlowSpec(
				event,
				"Open the HR cases for " + event,
				"Lifecycle event",
				"AFTER_INSERT",
				tasks.stream()
						.map(task -> new PublishPackageRequest.StepSpec("TASK", null, "HR case", task, "HR General", null, null, null, null, null, null, null, null, null))
						.toList(),
				"Event",
				event
		);
	}

	private static PublishPackageRequest.SlaSpec reply() {
		return new PublishPackageRequest.SlaSpec(
				"Reply within two business days",
				"An open HR case is due in two business days",
				"HR case",
				"State",
				"Open",
				"State",
				"Closed",
				960,
				"BUSINESS"
		);
	}

	private static PublishPackageRequest.CatalogSpec catalog() {
		return new PublishPackageRequest.CatalogSpec("HR services", List.of(
				item("Employment verification letter", "General — Ask HR for a letter that confirms your employment.", "Prepare the employment letter", "HR General", null),
				item("Payroll question", "Payroll — Ask a question about pay, tax, or a payslip.", "Answer the payroll question", "HR Payroll", null),
				item("Personal data change", "General — Ask HR to update your personal details.", "Update the personal details", "HR General", null),
				item("Employee relations concern", "Employee relations — Raise a confidential concern with employee relations.", "Review the concern", "HR Employee Relations", null)
		));
	}

	private static PublishPackageRequest.CatalogSpec catalogWithTopics() {
		return new PublishPackageRequest.CatalogSpec("HR services", List.of(
				item("Benefits question", "Benefits — Ask about leave balances, insurance, or other benefits.", "Answer the benefits question", "HR General", "Benefits"),
				item("Employment verification letter", "Workplace — Ask HR for a letter that confirms your employment.", "Prepare the employment letter", "HR General", "Workplace"),
				item("Payroll question", "Payroll — Ask a question about pay, tax, or a payslip.", "Answer the payroll question", "HR Payroll", "Payroll"),
				item("Personal data change", "Life events — Ask HR to update your personal details.", "Update the personal details", "HR General", "Life events"),
				item("Employee relations concern", "Workplace — Raise a confidential concern with employee relations.", "Review the concern", "HR Employee Relations", "Workplace")
		));
	}

	private static PublishPackageRequest.CatalogSpec catalogDepth() {
		return new PublishPackageRequest.CatalogSpec("HR services", List.of(
				item(
						"Benefits question",
						"Benefits — Ask about leave balances, insurance, or other benefits.",
						"Answer the benefits question",
						"HR General",
						"Benefits",
						q("What do you need", FieldType.TEXT, true),
						q("Benefit area", FieldType.CHOICE, true, List.of("Leave balance", "Insurance", "Retirement", "Other"))
				),
				item(
						"Leave request",
						"Benefits — Request time away from work.",
						"Review the leave request",
						"HR General",
						"Benefits",
						q("Leave type", FieldType.CHOICE, true, List.of("Annual", "Sick", "Unpaid", "Other")),
						q("Start date", FieldType.DATE, true),
						q("End date", FieldType.DATE, true),
						q("Reason", FieldType.TEXT, false)
				),
				item(
						"Payroll question",
						"Payroll — Ask a question about pay, tax, or a payslip.",
						"Answer the payroll question",
						"HR Payroll",
						"Payroll",
						q("What do you need", FieldType.TEXT, true),
						q("Pay period", FieldType.TEXT, false)
				),
				item(
						"Bank details update",
						"Payroll — Update where your salary is paid.",
						"Update bank details",
						"HR Payroll",
						"Payroll",
						q("Bank name", FieldType.TEXT, true),
						q("Account holder name", FieldType.TEXT, true),
						q("Effective from", FieldType.DATE, true)
				),
				item(
						"Payslip copy",
						"Payroll — Request a copy of a payslip.",
						"Send the payslip copy",
						"HR Payroll",
						"Payroll",
						q("Pay period or month", FieldType.TEXT, true),
						q("Delivery preference", FieldType.CHOICE, true, List.of("Portal", "Email", "Printed"))
				),
				item(
						"Tax document request",
						"Payroll — Request a tax or year-end document.",
						"Prepare the tax document",
						"HR Payroll",
						"Payroll",
						q("Document type", FieldType.CHOICE, true, List.of("Year-end statement", "Tax certificate", "Other")),
						q("Tax year", FieldType.TEXT, true)
				),
				item(
						"Personal data change",
						"Life events — Ask HR to update your personal details.",
						"Update the personal details",
						"HR General",
						"Life events",
						q("What should change", FieldType.TEXT, true),
						q("New value", FieldType.TEXT, true)
				),
				item(
						"Address change",
						"Life events — Update your home address on file.",
						"Update the address",
						"HR General",
						"Life events",
						q("New address", FieldType.TEXT, true),
						q("Effective from", FieldType.DATE, true)
				),
				item(
						"Name change",
						"Life events — Update your legal or preferred name.",
						"Update the name on file",
						"HR General",
						"Life events",
						q("New full name", FieldType.TEXT, true),
						q("Effective from", FieldType.DATE, true),
						q("Supporting note", FieldType.TEXT, false)
				),
				item(
						"Employment verification letter",
						"Workplace — Ask HR for a letter that confirms your employment.",
						"Prepare the employment letter",
						"HR General",
						"Workplace",
						q("Who needs the letter", FieldType.TEXT, true),
						q("Any extra wording", FieldType.TEXT, false)
				),
				item(
						"Equipment return",
						"Workplace — Return a laptop, badge, or other company equipment.",
						"Process the equipment return",
						"HR General",
						"Workplace",
						q("Equipment", FieldType.TEXT, true),
						q("Asset tag or serial", FieldType.TEXT, false),
						q("Return date", FieldType.DATE, true)
				),
				item(
						"Employee relations concern",
						"Workplace — Raise a confidential concern with employee relations.",
						"Review the concern",
						"HR Employee Relations",
						"Workplace",
						q("What happened", FieldType.TEXT, true),
						q("When did it happen", FieldType.DATE, false)
				)
		));
	}

	private static PublishPackageRequest.CatalogSpec catalogJourneys() {
		List<PublishPackageRequest.CatalogItemSpec> items = new java.util.ArrayList<>(catalogDepth().items());
		items.add(lifecycleItem(
				"Start leave journey",
				"Life events — Ask your manager to approve leave and open the leave checklist.",
				"Start leave journey",
				"HR General",
				"Life events",
				q("Leave type", FieldType.CHOICE, true, List.of("Annual", "Sick", "Unpaid", "Parental", "Other")),
				q("Start date", FieldType.DATE, true),
				q("End date", FieldType.DATE, true),
				q("Cover plan", FieldType.TEXT, false)
		));
		items.add(lifecycleItem(
				"Start transfer journey",
				"Life events — Request a role or department transfer and open the transfer checklist.",
				"Start transfer journey",
				"HR General",
				"Life events",
				q("New job", FieldType.TEXT, true),
				q("New department", FieldType.TEXT, true),
				q("New location", FieldType.TEXT, false),
				q("Effective from", FieldType.DATE, true)
		));
		items.add(lifecycleItem(
				"Start offboarding journey",
				"Life events — Start exit processing with IT, payroll, facilities, and HR checklist tasks.",
				"Start offboarding journey",
				"HR General",
				"Life events",
				q("Last working day", FieldType.DATE, true),
				q("Reason", FieldType.CHOICE, true, List.of("Resignation", "End of contract", "Retirement", "Other")),
				q("Forwarding email", FieldType.TEXT, false)
		));
		return new PublishPackageRequest.CatalogSpec("HR services", items);
	}

	private static PublishPackageRequest.CatalogItemSpec item(String name, String detail, String work, String group, String topic) {
		return item(name, detail, work, group, topic, q("What do you need", FieldType.TEXT, true));
	}

	private static PublishPackageRequest.CatalogItemSpec item(
			String name,
			String detail,
			String work,
			String group,
			String topic,
			PublishPackageRequest.QuestionSpec... questions
	) {
		return new PublishPackageRequest.CatalogItemSpec(
				name,
				detail,
				List.of(questions),
				List.of(new PublishPackageRequest.FulfillmentSpec(work, group)),
				topic
		);
	}

	private static PublishPackageRequest.CatalogItemSpec lifecycleItem(
			String name,
			String detail,
			String work,
			String group,
			String topic,
			PublishPackageRequest.QuestionSpec... questions
	) {
		return new PublishPackageRequest.CatalogItemSpec(
				name,
				detail,
				List.of(questions),
				List.of(new PublishPackageRequest.FulfillmentSpec(work, group, "Lifecycle event")),
				topic
		);
	}

	private static PublishPackageRequest.QuestionSpec q(String label, FieldType type, boolean required) {
		return new PublishPackageRequest.QuestionSpec(label, type, required, null);
	}

	private static PublishPackageRequest.QuestionSpec q(String label, FieldType type, boolean required, List<String> choices) {
		return new PublishPackageRequest.QuestionSpec(label, type, required, choices);
	}

	private static PublishPackageRequest.FieldSpec text(String label, boolean required) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.TEXT, required, null, null, null);
	}

	private static PublishPackageRequest.FieldSpec reference(String label, String table) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.REFERENCE, true, null, null, table);
	}

	private static PublishPackageRequest.FieldSpec optionalReference(String label, String table) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.REFERENCE, false, null, null, table);
	}

	private static PublishPackageRequest.FieldSpec choice(String label, boolean required, List<String> choices) {
		return new PublishPackageRequest.FieldSpec(label, FieldType.CHOICE, required, choices, null, null);
	}

	private static PublishPackageRequest.RuleSpec allow(AccessOperation operation, String role) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.ALLOW, AccessSubject.ROLE, role, null, null, null);
	}

	private static PublishPackageRequest.RuleSpec row(AccessOperation operation, String role, RowCondition condition) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.ALLOW, AccessSubject.ROLE, role, null, null, condition);
	}

	private static PublishPackageRequest.RuleSpec denyField(AccessOperation operation, String role, String field) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.DENY, AccessSubject.ROLE, role, null, field, null);
	}

	static PublishPackageRequest fourteenth() {
		return new PublishPackageRequest(
				"HRSD",
				"HR Service Delivery",
				"Add Salary Slip, Personal Information Update, and Resignation & Offboarding catalog services",
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(),
				List.of(new PublishPackageRequest.CatalogSpec(
						"HR Services",
						List.of(
								new PublishPackageRequest.CatalogItemSpec(
										"Salary Slip",
										"Request your monthly salary slip or payroll statement",
										List.of(
												new PublishPackageRequest.QuestionSpec("Pay period (Month / Year)", FieldType.TEXT, true, List.of(), null)
										),
										List.of(),
										null
								),
								new PublishPackageRequest.CatalogItemSpec(
										"Personal Information Update",
										"Request an update to your address, phone number, or personal details",
										List.of(
												new PublishPackageRequest.QuestionSpec("Field to update", FieldType.CHOICE, true, List.of("Address", "Phone Number", "Emergency Contact"), null),
												new PublishPackageRequest.QuestionSpec("New value", FieldType.TEXT, true, List.of(), null)
										),
										List.of(),
										null
								),
								new PublishPackageRequest.CatalogItemSpec(
										"Resignation & Offboarding",
										"Initiate resignation, manager/HR approvals, and IT/Finance/Admin exit tasks",
										List.of(
												new PublishPackageRequest.QuestionSpec("Last working day", FieldType.TEXT, true, List.of(), null),
												new PublishPackageRequest.QuestionSpec("Reason for leaving", FieldType.TEXT, false, List.of(), null)
										),
										List.of(),
										null
								)
						)
				)),
				List.of()
		);
	}

}
