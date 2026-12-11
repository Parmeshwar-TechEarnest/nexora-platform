package com.platform.itsm;

import com.platform.applications.PackagePublisher;
import com.platform.domain.PackageVersionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class ItsmPackageSeeder implements ApplicationRunner {

	private final PackageVersionRepository versionRepository;
	private final PackagePublisher publisher;

	public ItsmPackageSeeder(PackageVersionRepository versionRepository, PackagePublisher publisher) {
		this.versionRepository = versionRepository;
		this.publisher = publisher;
	}

	@Override
	public void run(ApplicationArguments args) {
		Integer highest = versionRepository.highestVersion("ITSM");
		if (highest == null) {
			publisher.publish(ItsmServiceDelivery.first());
			highest = 1;
		}
		if (highest < 2) {
			publisher.publish(ItsmServiceDelivery.second());
			highest = 2;
		}
		if (highest < 3) {
			publisher.publish(ItsmServiceDelivery.third());
			highest = 3;
		}
		if (highest < 4) {
			publisher.publish(ItsmServiceDelivery.fourth());
		}
	}

}
