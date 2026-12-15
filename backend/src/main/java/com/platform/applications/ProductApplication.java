package com.platform.applications;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public enum ProductApplication {
	HRSD("HR Service Delivery", "Employee requests, HR cases, and onboarding.", true),
	HRIS("HRIS connectors", "Sync people and jobs from an external HRIS into the instance.", true),
	PAYR("Payroll engine", "Pay periods plus earning and deduction definitions for pay runs.", true),
	ECENT("Employee Center", "Configurable Employee Center pages and sections for the employee portal.", true),
	ITSM("IT Service Management", "Employees report incidents. The service desk groups them into a problem, asks one person to approve a change, and publishes an article employees can read.", false),
	CMDB("CMDB", "The service desk records a piece of equipment and links one item to another.", false),
	ITAM("IT Asset Management", "The service desk records a hardware asset and a software asset, and marks each one in use or retired.", false),
	ITOM("IT Operations Management", "The service desk records that something happened to a piece of equipment and links the event to the configuration item.", false),
	CUST("Customer Service", "The service desk records a request from a customer.", false),
	SECO("Security Operations", "The service desk records a security concern.", false),
	GRC("GRC", "The company records a risk it needs to watch.", false);

	private final String displayName;
	private final String description;
	private final boolean installable;

	ProductApplication(String displayName, String description, boolean installable) {
		this.displayName = displayName;
		this.description = description;
		this.installable = installable;
	}

	public String displayName() {
		return displayName;
	}

	public String description() {
		return description;
	}

	public boolean installable() {
		return installable;
	}

	public static ProductApplication fromCode(String code) {
		try {
			return ProductApplication.valueOf(code.trim().toUpperCase());
		} catch (IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown application");
		}
	}

}
