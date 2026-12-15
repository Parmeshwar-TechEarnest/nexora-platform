package com.platform.payroll;

import com.platform.applications.PackagePublisher;
import com.platform.domain.PackageVersionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class PayrollPackageSeeder implements ApplicationRunner {

	private final PackageVersionRepository versionRepository;
	private final PackagePublisher publisher;

	public PayrollPackageSeeder(PackageVersionRepository versionRepository, PackagePublisher publisher) {
		this.versionRepository = versionRepository;
		this.publisher = publisher;
	}

	@Override
	public void run(ApplicationArguments args) {
		Integer highest = versionRepository.highestVersion("PAYR");
		if (highest == null) {
			publisher.publish(PayrollDelivery.first());
			highest = 1;
		}
		if (highest < 2) {
			publisher.publish(PayrollDelivery.second());
		}
	}

}
