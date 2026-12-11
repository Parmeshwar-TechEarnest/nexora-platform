package com.platform.applications;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.ClientSubscriptionRepository;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.PackageVersion;
import com.platform.domain.PackageVersionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class ModuleAccess {

	private final CustomerInstanceRepository instanceRepository;
	private final ClientSubscriptionRepository subscriptionRepository;
	private final PackageVersionRepository versionRepository;

	public ModuleAccess(
			CustomerInstanceRepository instanceRepository,
			ClientSubscriptionRepository subscriptionRepository,
			PackageVersionRepository versionRepository
	) {
		this.instanceRepository = instanceRepository;
		this.subscriptionRepository = subscriptionRepository;
		this.versionRepository = versionRepository;
	}

	public boolean allows(PlatformPrincipal principal, String applicationName) {
		String code = codeForName(applicationName);
		return code == null || enabled(principal.getInstanceId(), code);
	}

	public void requireApplication(PlatformPrincipal principal, String applicationName) {
		if (!allows(principal, applicationName)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, applicationName + " is not included in the subscription");
		}
	}

	public boolean enabled(PlatformPrincipal principal, String code) {
		String normalized = code == null ? "" : code.trim().toUpperCase();
		return enabled(principal.getInstanceId(), normalized);
	}

	public void require(PlatformPrincipal principal, String code) {
		String normalized = code == null ? "" : code.trim().toUpperCase();
		if (!enabled(principal.getInstanceId(), normalized)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, name(normalized) + " is not included in the subscription");
		}
	}

	private boolean enabled(UUID instanceId, String code) {
		CustomerInstance instance = instanceRepository.findById(instanceId).orElse(null);
		if (instance == null || instance.getClient() == null) {
			return false;
		}
		return subscriptionRepository.findByClientId(instance.getClient().getId())
				.map(subscription -> subscription.getProducts().contains(code))
				.orElse(false);
	}

	private String codeForName(String applicationName) {
		if (applicationName == null || applicationName.isBlank()) {
			return null;
		}
		for (ProductApplication application : ProductApplication.values()) {
			if (application.displayName().equals(applicationName)) {
				return application.name();
			}
		}
		for (PackageVersion version : versionRepository.findAll()) {
			if (applicationName.equals(version.getName())) {
				return version.getCode();
			}
		}
		return null;
	}

	private String name(String code) {
		for (ProductApplication application : ProductApplication.values()) {
			if (application.name().equals(code)) {
				return application.displayName();
			}
		}
		return versionRepository.findFirstByCodeOrderByVersionNumberDesc(code)
				.map(PackageVersion::getName)
				.orElse(code);
	}

}
