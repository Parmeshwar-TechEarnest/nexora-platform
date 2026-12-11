package com.platform.operator;

import com.platform.applications.PackagePublisher;
import com.platform.applications.PackageVersionResponse;
import com.platform.applications.PublishPackageRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/operator/packages")
public class PackageController {

	private final OperatorAuthService authService;
	private final PackagePublisher publisher;

	public PackageController(OperatorAuthService authService, PackagePublisher publisher) {
		this.authService = authService;
		this.publisher = publisher;
	}

	@GetMapping
	public List<PackageVersionResponse> list() {
		authService.current();
		return publisher.list();
	}

	@PostMapping
	public PackageVersionResponse publish(@Valid @RequestBody PublishPackageRequest request) {
		authService.current();
		return publisher.publish(request);
	}

}
