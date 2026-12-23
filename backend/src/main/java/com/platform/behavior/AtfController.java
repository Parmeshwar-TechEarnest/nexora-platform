package com.platform.behavior;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.AtfSuite;
import com.platform.domain.AtfSuiteRepository;
import com.platform.records.RecordService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/atf")
public class AtfController {

	private final AtfSuiteRepository suites;
	private final RecordService recordService;

	public AtfController(AtfSuiteRepository suites, RecordService recordService) {
		this.suites = suites;
		this.recordService = recordService;
	}

	@GetMapping("/suites")
	public List<AtfSuite> list(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		return suites.findByInstanceIdOrderByNameAsc(principal.getInstanceId());
	}

	@PostMapping("/suites")
	public AtfSuite create(Authentication authentication, @Valid @RequestBody CreateSuiteRequest request) {
		PlatformPrincipal principal = requireAdmin(authentication);
		AtfSuite suite = new AtfSuite();
		suite.setId(UUID.randomUUID());
		suite.setInstanceId(principal.getInstanceId());
		suite.setName(request.name().trim());
		suite.setTableId(request.tableId());
		suite.setAssertMinRecords(Math.max(0, request.assertMinRecords()));
		suite.setLastStatus("NOT_RUN");
		suite.setCreatedAt(Instant.now());
		return suites.save(suite);
	}

	@PostMapping("/suites/{id}/run")
	public AtfSuite run(Authentication authentication, @PathVariable UUID id) {
		PlatformPrincipal principal = requireAdmin(authentication);
		AtfSuite suite = suites.findByIdAndInstanceId(id, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ATF suite not found"));
		int count = recordService.list(principal, suite.getTableId(), List.of()).size();
		boolean passed = count >= suite.getAssertMinRecords();
		suite.setLastStatus(passed ? "PASSED" : "FAILED");
		suite.setLastMessage("Found " + count + " records (expected >= " + suite.getAssertMinRecords() + ")");
		suite.setLastRunAt(Instant.now());
		return suites.save(suite);
	}

	private PlatformPrincipal requireAdmin(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal
				&& "ADMIN".equalsIgnoreCase(platformPrincipal.getRole())) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
	}

	public record CreateSuiteRequest(@NotBlank String name, @NotNull UUID tableId, int assertMinRecords) {}
}
