package com.platform.itsm;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.ItsmChange;
import com.platform.domain.ItsmChangeRepository;
import com.platform.domain.ItsmOnCallShift;
import com.platform.domain.ItsmOnCallShiftRepository;
import com.platform.domain.ItsmProblem;
import com.platform.domain.ItsmProblemRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
@RequestMapping("/api/itsm")
public class ItsmDepthController {

	private final ItsmChangeRepository changes;
	private final ItsmProblemRepository problems;
	private final ItsmOnCallShiftRepository shifts;

	public ItsmDepthController(
			ItsmChangeRepository changes,
			ItsmProblemRepository problems,
			ItsmOnCallShiftRepository shifts
	) {
		this.changes = changes;
		this.problems = problems;
		this.shifts = shifts;
	}

	@GetMapping("/changes")
	public List<ItsmChange> listChanges(Authentication authentication) {
		PlatformPrincipal principal = principal(authentication);
		return changes.findTop50ByInstanceIdOrderByCreatedAtDesc(principal.getInstanceId());
	}

	@PostMapping("/changes")
	public ItsmChange createChange(Authentication authentication, @Valid @RequestBody CreateChangeRequest request) {
		PlatformPrincipal principal = principal(authentication);
		ItsmChange entity = new ItsmChange();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setNumber("CHG" + String.format("%05d", (int) (changes.count() + 1)));
		entity.setShortDescription(request.shortDescription().trim());
		entity.setRisk(request.risk() == null || request.risk().isBlank() ? "MEDIUM" : request.risk().trim().toUpperCase());
		entity.setState("CAB_APPROVAL");
		entity.setImplementationPlan(request.implementationPlan() == null ? "" : request.implementationPlan().trim());
		entity.setCreatedAt(Instant.now());
		return changes.save(entity);
	}

	@PostMapping("/changes/{id}/cab-approve")
	public ItsmChange cabApprove(Authentication authentication, @PathVariable UUID id) {
		PlatformPrincipal principal = principal(authentication);
		ItsmChange entity = changes.findByIdAndInstanceId(id, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Change not found"));
		entity.setState("SCHEDULED");
		entity.setCabApprovedBy(principal.getUsername());
		return changes.save(entity);
	}

	@GetMapping("/problems")
	public List<ItsmProblem> listProblems(Authentication authentication) {
		PlatformPrincipal principal = principal(authentication);
		return problems.findTop50ByInstanceIdOrderByCreatedAtDesc(principal.getInstanceId());
	}

	@PostMapping("/problems")
	public ItsmProblem createProblem(Authentication authentication, @Valid @RequestBody CreateProblemRequest request) {
		PlatformPrincipal principal = principal(authentication);
		ItsmProblem entity = new ItsmProblem();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setNumber("PRB" + String.format("%05d", (int) (problems.count() + 1)));
		entity.setShortDescription(request.shortDescription().trim());
		entity.setRootCause(request.rootCause() == null ? "" : request.rootCause().trim());
		entity.setWorkaround(request.workaround() == null ? "" : request.workaround().trim());
		entity.setKnownError(request.knownError());
		entity.setState("INVESTIGATING");
		entity.setCreatedAt(Instant.now());
		return problems.save(entity);
	}

	@GetMapping("/on-call")
	public List<ItsmOnCallShift> listOnCall(Authentication authentication) {
		PlatformPrincipal principal = principal(authentication);
		return shifts.findByInstanceIdOrderByTeamNameAsc(principal.getInstanceId());
	}

	@PostMapping("/on-call")
	public ItsmOnCallShift createOnCall(Authentication authentication, @Valid @RequestBody CreateOnCallRequest request) {
		PlatformPrincipal principal = principal(authentication);
		ItsmOnCallShift entity = new ItsmOnCallShift();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setTeamName(request.teamName().trim());
		entity.setPrimaryAgent(request.primaryAgent().trim());
		entity.setBackupAgent(request.backupAgent() == null ? "" : request.backupAgent().trim());
		entity.setShiftWindow(request.shiftWindow() == null || request.shiftWindow().isBlank() ? "24x7" : request.shiftWindow().trim());
		entity.setCreatedAt(Instant.now());
		return shifts.save(entity);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

	public record CreateChangeRequest(@NotBlank String shortDescription, String risk, String implementationPlan) {}
	public record CreateProblemRequest(@NotBlank String shortDescription, String rootCause, String workaround, boolean knownError) {}
	public record CreateOnCallRequest(@NotBlank String teamName, @NotBlank String primaryAgent, String backupAgent, String shiftWindow) {}
}
