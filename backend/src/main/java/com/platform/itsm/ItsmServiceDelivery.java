package com.platform.itsm;

import com.platform.applications.PublishPackageRequest;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;
import com.platform.domain.RowCondition;

import java.util.List;

public final class ItsmServiceDelivery {

	private ItsmServiceDelivery() {
	}

	public static PublishPackageRequest first() {
		return new PublishPackageRequest(
				"ITSM",
				"IT Service Management",
				"Employees report incidents to the service desk.",
				List.of(incident()),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(opened()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalog()),
				List.of(assignDesk())
		);
	}

	public static PublishPackageRequest second() {
		return new PublishPackageRequest(
				"ITSM",
				"IT Service Management",
				"Employees report incidents. The service desk groups them into a problem.",
				List.of(problem(), incidentLinked()),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(opened()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalog()),
				List.of(assignDesk(), assignProblem())
		);
	}

	public static PublishPackageRequest third() {
		return new PublishPackageRequest(
				"ITSM",
				"IT Service Management",
				"Employees report incidents. The service desk groups them into a problem and asks one person to approve a change.",
				List.of(problem(), incidentLinked(), change()),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(opened(), askApproval()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalog()),
				List.of(assignDesk(), assignProblem(), assignChange())
		);
	}

	public static PublishPackageRequest fourth() {
		return new PublishPackageRequest(
				"ITSM",
				"IT Service Management",
				"Employees report incidents. The service desk groups them into a problem, asks one person to approve a change, and publishes an article employees can read.",
				List.of(problem(), incidentLinked(), change(), article()),
				List.of(new PublishPackageRequest.RoleSpec("IT_AGENT", "IT agent")),
				List.of(),
				List.of(opened(), askApproval()),
				List.of(openedNotice()),
				List.of(reply()),
				List.of(catalog()),
				List.of(assignDesk(), assignProblem(), assignChange(), assignArticle(), keepPrivate())
		);
	}

	private static PublishPackageRequest.TableSpec incident() {
		return new PublishPackageRequest.TableSpec(
				"Incident",
				true,
				"INC",
				"Service Desk",
				List.of(choice("Category", false, List.of("Hardware", "Software", "Access", "Other"))),
				List.of(
						new PublishPackageRequest.SectionSpec("Incident", List.of("Number", "State", "Category", "Short description", "Description")),
						new PublishPackageRequest.SectionSpec("People", List.of("Opened for", "Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "State", "Category", "Opened for"), "Number", "DESC"),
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
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec problem() {
		return new PublishPackageRequest.TableSpec(
				"Problem",
				true,
				"PRB",
				"Service Desk",
				List.of(text("Cause", false)),
				List.of(
						new PublishPackageRequest.SectionSpec("Problem", List.of("Number", "State", "Short description", "Description", "Cause")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "State", "Cause"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				List.of(new PublishPackageRequest.RelatedSpec("Incidents", "Incident", "Problem"))
		);
	}

	private static PublishPackageRequest.TableSpec incidentLinked() {
		return new PublishPackageRequest.TableSpec(
				"Incident",
				true,
				"INC",
				"Service Desk",
				List.of(
						choice("Category", false, List.of("Hardware", "Software", "Access", "Other")),
						new PublishPackageRequest.FieldSpec("Problem", FieldType.REFERENCE, false, null, null, "Problem")
				),
				List.of(
						new PublishPackageRequest.SectionSpec("Incident", List.of("Number", "State", "Category", "Short description", "Description")),
						new PublishPackageRequest.SectionSpec("People", List.of("Opened for", "Assignment group", "Assigned to", "Problem")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "State", "Category", "Opened for"), "Number", "DESC"),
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
						denyField(AccessOperation.WRITE, "EMPLOYEE", "Problem"),
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec change() {
		return new PublishPackageRequest.TableSpec(
				"Change",
				true,
				"CHG",
				"Service Desk",
				List.of(
						new PublishPackageRequest.FieldSpec("Approver", FieldType.REFERENCE, true, null, null, "Person"),
						choice("Decision", false, List.of("Approved", "Rejected"))
				),
				List.of(
						new PublishPackageRequest.SectionSpec("Change", List.of("Number", "State", "Short description", "Description", "Decision")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to", "Approver")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "State", "Decision", "Approver"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.TableSpec article() {
		return new PublishPackageRequest.TableSpec(
				"Knowledge",
				true,
				"KB",
				"Service Desk",
				List.of(choice("Published", false, List.of("No", "Yes"))),
				List.of(
						new PublishPackageRequest.SectionSpec("Article", List.of("Number", "State", "Short description", "Description", "Published")),
						new PublishPackageRequest.SectionSpec("People", List.of("Assignment group", "Assigned to")),
						new PublishPackageRequest.SectionSpec("Notes", List.of("Comments", "Work notes"))
				),
				new PublishPackageRequest.ListSpec(List.of("Number", "Short description", "Published", "State"), "Number", "DESC"),
				List.of(
						allow(AccessOperation.CREATE, "IT_AGENT"),
						allow(AccessOperation.READ, "IT_AGENT"),
						allow(AccessOperation.WRITE, "IT_AGENT"),
						allow(AccessOperation.READ, "EMPLOYEE"),
						row(AccessOperation.READ, "EMPLOYEE", RowCondition.PUBLISHED),
						denyField(AccessOperation.READ, "EMPLOYEE", "Work notes"),
						denyField(AccessOperation.WRITE, "EMPLOYEE", "Work notes")
				),
				List.of()
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec assignDesk() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Assign the service desk",
				"Incident",
				"Assignment group",
				"",
				"Assignment group",
				"Service Desk",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec assignProblem() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Assign the problem to the service desk",
				"Problem",
				"Assignment group",
				"",
				"Assignment group",
				"Service Desk",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec assignChange() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Assign the change to the service desk",
				"Change",
				"Assignment group",
				"",
				"Assignment group",
				"Service Desk",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec assignArticle() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Assign the article to the service desk",
				"Knowledge",
				"Assignment group",
				"",
				"Assignment group",
				"Service Desk",
				null,
				null
		);
	}

	private static PublishPackageRequest.BusinessRuleSpec keepPrivate() {
		return new PublishPackageRequest.BusinessRuleSpec(
				"Keep an article private",
				"Knowledge",
				"Published",
				"",
				"Published",
				"No",
				null,
				null
		);
	}

	private static PublishPackageRequest.NotificationSpec openedNotice() {
		return new PublishPackageRequest.NotificationSpec(
				"Incident opened",
				"Tell the person their incident was opened",
				"Incident {Number} is open",
				"We opened {Short description} for you."
		);
	}

	private static PublishPackageRequest.FlowSpec opened() {
		return new PublishPackageRequest.FlowSpec(
				"Tell the person",
				"Notify the person named on the incident",
				"Incident",
				"AFTER_INSERT",
				List.of(new PublishPackageRequest.StepSpec("NOTIFY", null, null, null, null, "Incident opened", "Opened for", null, null, null, null, null, null, null)),
				null,
				null
		);
	}

	private static PublishPackageRequest.FlowSpec askApproval() {
		return new PublishPackageRequest.FlowSpec(
				"Ask for approval",
				"Ask the named person to approve the change",
				"Change",
				"AFTER_INSERT",
				List.of(new PublishPackageRequest.StepSpec("APPROVAL", "Approver", null, null, null, null, null, null, null, null, null, null, null, null)),
				null,
				null
		);
	}

	private static PublishPackageRequest.SlaSpec reply() {
		return new PublishPackageRequest.SlaSpec(
				"Reply within one business day",
				"An open incident is due in one business day",
				"Incident",
				"State",
				"Open",
				"State",
				"Closed",
				480,
				"BUSINESS"
		);
	}

	private static PublishPackageRequest.CatalogSpec catalog() {
		return new PublishPackageRequest.CatalogSpec("IT services", List.of(
				new PublishPackageRequest.CatalogItemSpec(
						"Report something broken",
						"Service Desk — Tell the service desk what is broken.",
						List.of(new PublishPackageRequest.QuestionSpec("What is broken", FieldType.TEXT, true, null)),
						List.of(new PublishPackageRequest.FulfillmentSpec("Report something broken", "Service Desk", "Incident"))
				)
		));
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

	private static PublishPackageRequest.RuleSpec row(AccessOperation operation, String role, RowCondition condition) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.ALLOW, AccessSubject.ROLE, role, null, null, condition);
	}

	private static PublishPackageRequest.RuleSpec denyField(AccessOperation operation, String role, String field) {
		return new PublishPackageRequest.RuleSpec(operation, AccessDecision.DENY, AccessSubject.ROLE, role, null, field, null);
	}

}
