package com.platform.hris;

import com.platform.applications.PackagePublisher;
import com.platform.domain.PackageVersionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class HrisPackageSeeder implements ApplicationRunner {

	private final PackageVersionRepository versionRepository;
	private final PackagePublisher publisher;

	public HrisPackageSeeder(PackageVersionRepository versionRepository, PackagePublisher publisher) {
		this.versionRepository = versionRepository;
		this.publisher = publisher;
	}

	@Override
	public void run(ApplicationArguments args) {
		Integer highest = versionRepository.highestVersion("HRIS");
		if (highest == null) {
			publisher.publish(HrisDelivery.first());
			highest = 1;
		}
		if (highest < 2) {
			publisher.publish(HrisDelivery.second());
			highest = 2;
		}
		if (highest < 3) {
			publisher.publish(HrisDelivery.third());
		}
	}

}
