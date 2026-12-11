package com.platform.customer;

import com.platform.applications.PackagePublisher;
import com.platform.domain.PackageVersionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class CustomerPackageSeeder implements ApplicationRunner {

	private final PackageVersionRepository versionRepository;
	private final PackagePublisher publisher;

	public CustomerPackageSeeder(PackageVersionRepository versionRepository, PackagePublisher publisher) {
		this.versionRepository = versionRepository;
		this.publisher = publisher;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (versionRepository.highestVersion("CUST") == null) {
			publisher.publish(CustomerServiceDelivery.first());
		}
	}

}
