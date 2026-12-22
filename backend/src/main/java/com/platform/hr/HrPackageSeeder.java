package com.platform.hr;

import com.platform.applications.PackagePublisher;
import com.platform.domain.PackageVersionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class HrPackageSeeder implements ApplicationRunner {

	private final PackageVersionRepository versionRepository;
	private final PackagePublisher publisher;

	public HrPackageSeeder(PackageVersionRepository versionRepository, PackagePublisher publisher) {
		this.versionRepository = versionRepository;
		this.publisher = publisher;
	}

	@Override
	public void run(ApplicationArguments args) {
		Integer highest = versionRepository.highestVersion("HRSD");
		if (highest == null) {
			publisher.publish(HrServiceDelivery.first());
			highest = 1;
		}
		if (highest < 2) {
			publisher.publish(HrServiceDelivery.second());
			highest = 2;
		}
		if (highest < 3) {
			publisher.publish(HrServiceDelivery.third());
			highest = 3;
		}
		if (highest < 4) {
			publisher.publish(HrServiceDelivery.fourth());
			highest = 4;
		}
		if (highest < 5) {
			publisher.publish(HrServiceDelivery.fifth());
			highest = 5;
		}
		if (highest < 6) {
			publisher.publish(HrServiceDelivery.sixth());
			highest = 6;
		}
		if (highest < 7) {
			publisher.publish(HrServiceDelivery.seventh());
			highest = 7;
		}
		if (highest < 8) {
			publisher.publish(HrServiceDelivery.eighth());
			highest = 8;
		}
		if (highest < 9) {
			publisher.publish(HrServiceDelivery.ninth());
			highest = 9;
		}
		if (highest < 10) {
			publisher.publish(HrServiceDelivery.tenth());
			highest = 10;
		}
		if (highest < 11) {
			publisher.publish(HrServiceDelivery.eleventh());
			highest = 11;
		}
		if (highest < 12) {
			publisher.publish(HrServiceDelivery.twelfth());
			highest = 12;
		}
		if (highest < 13) {
			publisher.publish(HrServiceDelivery.thirteenth());
			highest = 13;
		}
		if (highest < 14) {
			publisher.publish(HrServiceDelivery.fourteenth());
		}
	}

}
