package com.platform.jobs;

import com.platform.auth.PlatformPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

	private final JobService jobService;

	public JobController(JobService jobService) {
		this.jobService = jobService;
	}

	@GetMapping
	public List<JobResponse> list(Authentication authentication) {
		return jobService.list(principal(authentication));
	}

	@PostMapping
	public JobResponse create(Authentication authentication, @RequestBody CreateJobRequest request) {
		return jobService.create(principal(authentication), request);
	}

	@PostMapping("/{jobId}/run")
	public JobResponse runNow(Authentication authentication, @PathVariable UUID jobId) {
		return jobService.runNow(principal(authentication), jobId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
