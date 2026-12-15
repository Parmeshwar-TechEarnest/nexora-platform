package com.platform.portal;

import com.platform.applications.PackagePublisher;
import com.platform.domain.PackageVersionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class EmployeeCenterPackageSeeder implements ApplicationRunner {

	private final PackageVersionRepository versionRepository;
	private final PackagePublisher publisher;

	public EmployeeCenterPackageSeeder(PackageVersionRepository versionRepository, PackagePublisher publisher) {
		this.versionRepository = versionRepository;
		this.publisher = publisher;
	}

	@Override
	public void run(ApplicationArguments args) {
		Integer highest = versionRepository.highestVersion("ECENT");
		if (highest == null) {
			publisher.publish(EmployeeCenterDelivery.first());
			highest = 1;
		}
		if (highest < 2) {
			publisher.publish(EmployeeCenterDelivery.second());
			highest = 2;
		}
		if (highest < 3) {
			publisher.publish(EmployeeCenterDelivery.third());
			highest = 3;
		}
		if (highest < 4) {
			publisher.publish(EmployeeCenterDelivery.fourth());
		}
	}

}
