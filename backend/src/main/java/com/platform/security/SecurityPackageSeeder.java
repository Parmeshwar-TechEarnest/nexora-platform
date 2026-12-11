package com.platform.security;

import com.platform.applications.PackagePublisher;
import com.platform.domain.PackageVersionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class SecurityPackageSeeder implements ApplicationRunner {

	private final PackageVersionRepository versionRepository;
	private final PackagePublisher publisher;

	public SecurityPackageSeeder(PackageVersionRepository versionRepository, PackagePublisher publisher) {
		this.versionRepository = versionRepository;
		this.publisher = publisher;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (versionRepository.highestVersion("SECO") == null) {
			publisher.publish(SecurityServiceDelivery.first());
		}
	}

}
