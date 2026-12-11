package com.platform.operator;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/operator/instances")
public class InstanceManagerController {

	private final OperatorAuthService authService;
	private final InstanceManagerService instanceManagerService;

	public InstanceManagerController(OperatorAuthService authService, InstanceManagerService instanceManagerService) {
		this.authService = authService;
		this.instanceManagerService = instanceManagerService;
	}

	@GetMapping
	public List<InstanceResponse> list() {
		authService.current();
		return instanceManagerService.list();
	}

	@PostMapping
	public InstanceResponse create(@Valid @RequestBody CreateInstanceRequest request) {
		authService.current();
		return instanceManagerService.create(request);
	}

	@PutMapping("/{id}/sso")
	public InstanceResponse sso(@PathVariable UUID id, @RequestBody SsoSwitchRequest request) {
		authService.current();
		Boolean enabled = request == null ? null : request.enabled();
		return instanceManagerService.setSso(id, enabled);
	}

	@PutMapping("/{id}/release-track")
	public InstanceResponse releaseTrack(@PathVariable UUID id, @RequestBody ReleaseTrackRequest request) {
		authService.current();
		String releaseTrack = request == null ? null : request.releaseTrack();
		return instanceManagerService.setReleaseTrack(id, releaseTrack);
	}

	@PutMapping("/{id}/storage-limit")
	public InstanceResponse storageLimit(@PathVariable UUID id, @RequestBody StorageLimitRequest request) {
		authService.current();
		Integer storageLimitMb = request == null ? null : request.storageLimitMb();
		return instanceManagerService.setStorageLimit(id, storageLimitMb);
	}

	@PutMapping("/{id}/request-limit")
	public InstanceResponse requestLimit(@PathVariable UUID id, @RequestBody RequestLimitRequest request) {
		authService.current();
		Integer requestsPerMinute = request == null ? null : request.requestsPerMinute();
		return instanceManagerService.setRequestLimit(id, requestsPerMinute);
	}

	@PutMapping("/{id}/people-limit")
	public InstanceResponse peopleLimit(@PathVariable UUID id, @RequestBody PeopleLimitRequest request) {
		authService.current();
		Integer peopleLimit = request == null ? null : request.peopleLimit();
		return instanceManagerService.setPeopleLimit(id, peopleLimit);
	}

	@PutMapping("/{id}/module")
	public InstanceResponse module(@PathVariable UUID id, @RequestBody ModuleFlagRequest request) {
		authService.current();
		String code = request == null ? null : request.code();
		Boolean enabled = request == null ? null : request.enabled();
		return instanceManagerService.setModule(id, code, enabled);
	}

	@PostMapping("/{id}/development")
	public InstanceResponse development(@PathVariable UUID id, @Valid @RequestBody CreateDevelopmentRequest request) {
		authService.current();
		return instanceManagerService.createDevelopment(id, request);
	}

	@PostMapping("/{id}/uat")
	public InstanceResponse uat(@PathVariable UUID id, @Valid @RequestBody CreateDevelopmentRequest request) {
		authService.current();
		return instanceManagerService.createUat(id, request);
	}

}
