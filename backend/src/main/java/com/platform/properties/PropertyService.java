package com.platform.properties;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.CustomerInstance;
import com.platform.domain.SystemProperty;
import com.platform.domain.SystemPropertyRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class PropertyService {

	public static final String MAIL_FROM = "mail.from";
	public static final String MAIL_ENABLED = "mail.enabled";
	public static final String INTEGRATION_ADDRESS = "integration.address";

	private final SystemPropertyRepository repository;
	private final String defaultFrom;

	public PropertyService(
			SystemPropertyRepository repository,
			@Value("${platform.mail.from:notifications@localhost}") String defaultFrom
	) {
		this.repository = repository;
		this.defaultFrom = defaultFrom;
	}

	@Transactional
	public void ensure(CustomerInstance instance) {
		putDefault(instance.getId(), MAIL_FROM, defaultFrom, "Address notifications are sent from");
		putDefault(instance.getId(), MAIL_ENABLED, "true", "Send notification email when mail is configured");
		putDefault(instance.getId(), INTEGRATION_ADDRESS, "", "Address that receives a call after a record is saved");
	}

	@Transactional(readOnly = true)
	public List<PropertyResponse> list(PlatformPrincipal principal) {
		requireAdmin(principal);
		return repository.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(property -> new PropertyResponse(property.getName(), property.getValue(), property.getDescription()))
				.toList();
	}

	@Transactional
	public PropertyResponse save(PlatformPrincipal principal, SavePropertyRequest request) {
		requireAdmin(principal);
		String name = normalize(request.name());
		SystemProperty property = repository.findByInstanceIdAndName(principal.getInstanceId(), name).orElseGet(SystemProperty::new);
		if (property.getId() == null) {
			property.setId(UUID.randomUUID());
			property.setInstanceId(principal.getInstanceId());
			property.setName(name);
		}
		property.setValue(request.value().trim());
		checkAddress(name, property.getValue());
		property.setDescription(request.description() == null ? "" : request.description().trim());
		property.setUpdatedAt(Instant.now());
		repository.save(property);
		return new PropertyResponse(property.getName(), property.getValue(), property.getDescription());
	}

	@Transactional
	public void apply(UUID instanceId, String name, String value, String description) {
		String normalized = normalize(name);
		SystemProperty property = repository.findByInstanceIdAndName(instanceId, normalized).orElseGet(SystemProperty::new);
		if (property.getId() == null) {
			property.setId(UUID.randomUUID());
			property.setInstanceId(instanceId);
			property.setName(normalized);
		}
		property.setValue(value == null ? "" : value.trim());
		checkAddress(normalized, property.getValue());
		property.setDescription(description == null ? "" : description.trim());
		property.setUpdatedAt(Instant.now());
		repository.save(property);
	}

	@Transactional(readOnly = true)
	public String value(UUID instanceId, String name, String fallback) {
		return repository.findByInstanceIdAndName(instanceId, name).map(SystemProperty::getValue).orElse(fallback);
	}

	@Transactional(readOnly = true)
	public boolean enabled(UUID instanceId, String name) {
		return !"false".equalsIgnoreCase(value(instanceId, name, "true").trim());
	}

	private void checkAddress(String name, String value) {
		if (INTEGRATION_ADDRESS.equals(name) && value != null && !value.isBlank()) {
			com.platform.integration.OutboundService.requireHttp(value);
		}
	}

	private void putDefault(UUID instanceId, String name, String value, String description) {
		if (repository.findByInstanceIdAndName(instanceId, name).isPresent()) {
			return;
		}
		SystemProperty property = new SystemProperty();
		property.setId(UUID.randomUUID());
		property.setInstanceId(instanceId);
		property.setName(name);
		property.setValue(value);
		property.setDescription(description);
		property.setUpdatedAt(Instant.now());
		repository.save(property);
	}

	private String normalize(String name) {
		String normalized = name == null ? "" : name.trim().toLowerCase();
		if (!normalized.matches("[a-z][a-z0-9.]{1,79}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A property name uses lowercase letters, digits, and dots");
		}
		return normalized;
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can open system properties");
		}
	}

}
