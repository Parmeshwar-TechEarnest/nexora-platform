package com.platform.hr;

import com.platform.applications.ModuleAccess;
import com.platform.auth.PlatformPrincipal;
import com.platform.domain.CustomerInstance;
import com.platform.domain.InstalledApplicationRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class HrPortalService {

	private static final Set<String> STATES = Set.of("OPEN", "IN_PROGRESS", "CLOSED");
	private static final List<String> ONBOARDING_TASKS = List.of(
			"Complete HR profile",
			"Set up payroll",
			"Manager welcome",
			"Facilities request"
	);

	private final InstalledApplicationRepository installedRepository;
	private final PlatformUserRepository userRepository;
	private final HrServiceRepository serviceRepository;
	private final HrCaseRepository caseRepository;
	private final HrCaseNoteRepository noteRepository;
	private final HrCaseCounterRepository counterRepository;
	private final ModuleAccess moduleAccess;

	public HrPortalService(
			InstalledApplicationRepository installedRepository,
			PlatformUserRepository userRepository,
			HrServiceRepository serviceRepository,
			HrCaseRepository caseRepository,
			HrCaseNoteRepository noteRepository,
			HrCaseCounterRepository counterRepository,
			ModuleAccess moduleAccess
	) {
		this.installedRepository = installedRepository;
		this.userRepository = userRepository;
		this.serviceRepository = serviceRepository;
		this.caseRepository = caseRepository;
		this.noteRepository = noteRepository;
		this.counterRepository = counterRepository;
		this.moduleAccess = moduleAccess;
	}

	@Transactional(readOnly = true)
	public List<HrServiceResponse> services(PlatformPrincipal principal) {
		requireInstalled(principal);
		return serviceRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(service -> new HrServiceResponse(
						service.getCode(),
						service.getName(),
						service.getDescription(),
						service.getCenter(),
						service.isRestricted()
				))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<HrPersonResponse> people(PlatformPrincipal principal) {
		requireInstalled(principal);
		requireAdmin(principal);
		return userRepository.findByInstanceIdOrderByDisplayNameAsc(principal.getInstanceId()).stream()
				.map(user -> new HrPersonResponse(user.getUsername(), user.getDisplayName()))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<HrCaseSummary> cases(PlatformPrincipal principal) {
		requireInstalled(principal);
		boolean admin = admin(principal);
		return caseRepository.listVisible(principal.getInstanceId(), principal.getUserId(), admin).stream()
				.map(this::summary)
				.toList();
	}

	@Transactional(readOnly = true)
	public HrCaseResponse get(PlatformPrincipal principal, UUID caseId) {
		requireInstalled(principal);
		return detail(requireVisible(principal, caseId), principal);
	}

	@Transactional
	public HrCaseResponse open(PlatformPrincipal principal, OpenCaseRequest request) {
		requireInstalled(principal);
		HrService service = serviceRepository.findByInstanceIdAndCode(principal.getInstanceId(), request.serviceCode().trim())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a service from the catalog"));
		PlatformUser opener = currentUser(principal);
		HrCase hrCase = newCase(
				opener.getInstance(),
				null,
				service,
				request.subject().trim(),
				request.description().trim(),
				service.getCenter(),
				service.isRestricted(),
				opener,
				opener
		);
		return detail(caseRepository.save(hrCase), principal);
	}

	@Transactional
	public HrCaseResponse startOnboarding(PlatformPrincipal principal, StartOnboardingRequest request) {
		requireInstalled(principal);
		requireAdmin(principal);
		PlatformUser employee = userRepository.findByUsername(request.username().trim())
				.filter(user -> user.getInstance().getId().equals(principal.getInstanceId()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That person is not in this instance"));
		PlatformUser admin = currentUser(principal);
		HrCase parent = newCase(
				admin.getInstance(),
				null,
				null,
				"Onboarding",
				"Onboarding for " + employee.getDisplayName(),
				"GENERAL",
				false,
				admin,
				employee
		);
		caseRepository.save(parent);
		for (String task : ONBOARDING_TASKS) {
			caseRepository.save(newCase(
					admin.getInstance(),
					parent,
					null,
					task,
					task + " for " + employee.getDisplayName(),
					"GENERAL",
					false,
					admin,
					employee
			));
		}
		return detail(parent, principal);
	}

	@Transactional
	public HrCaseResponse addNote(PlatformPrincipal principal, UUID caseId, AddNoteRequest request) {
		requireInstalled(principal);
		HrCase hrCase = requireVisible(principal, caseId);
		String kind = request.kind().trim().toUpperCase(Locale.ROOT);
		if (!kind.equals("COMMENT") && !kind.equals("WORK_NOTE")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A note is either a comment or a work note");
		}
		if (kind.equals("WORK_NOTE") && !admin(principal)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Work notes are visible to HR only");
		}
		HrCaseNote note = new HrCaseNote();
		note.setId(UUID.randomUUID());
		note.setHrCase(hrCase);
		note.setAuthor(currentUser(principal));
		note.setKind(kind);
		note.setBody(request.body().trim());
		note.setCreatedAt(Instant.now());
		noteRepository.save(note);
		hrCase.setUpdatedAt(Instant.now());
		return detail(hrCase, principal);
	}

	@Transactional
	public HrCaseResponse updateState(PlatformPrincipal principal, UUID caseId, UpdateCaseRequest request) {
		requireInstalled(principal);
		requireAdmin(principal);
		HrCase hrCase = requireVisible(principal, caseId);
		String state = request.state().trim().toUpperCase(Locale.ROOT);
		if (!STATES.contains(state)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "State must be open, in progress, or closed");
		}
		hrCase.setState(state);
		hrCase.setUpdatedAt(Instant.now());
		return detail(hrCase, principal);
	}

	private HrCase newCase(
			CustomerInstance instance,
			HrCase parent,
			HrService service,
			String subject,
			String description,
			String center,
			boolean restricted,
			PlatformUser openedBy,
			PlatformUser openedFor
	) {
		HrCase hrCase = new HrCase();
		hrCase.setId(UUID.randomUUID());
		hrCase.setInstance(instance);
		hrCase.setParent(parent);
		hrCase.setService(service);
		hrCase.setCaseNumber(nextNumber(instance.getId()));
		hrCase.setSubject(subject);
		hrCase.setDescription(description);
		hrCase.setState("OPEN");
		hrCase.setCenter(center);
		hrCase.setRestricted(restricted);
		hrCase.setOpenedBy(openedBy);
		hrCase.setOpenedFor(openedFor);
		Instant now = Instant.now();
		hrCase.setCreatedAt(now);
		hrCase.setUpdatedAt(now);
		return hrCase;
	}

	private String nextNumber(UUID instanceId) {
		HrCaseCounter counter = counterRepository.lock(instanceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "HR Service Delivery is not ready for cases"));
		int number = counter.getNextNumber();
		counter.setNextNumber(number + 1);
		return String.format(Locale.ROOT, "HRC%07d", number);
	}

	private HrCase requireVisible(PlatformPrincipal principal, UUID caseId) {
		HrCase hrCase = caseRepository.findDetailed(principal.getInstanceId(), caseId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Case not found"));
		if (admin(principal)) {
			return hrCase;
		}
		boolean party = hrCase.getOpenedFor().getId().equals(principal.getUserId())
				|| hrCase.getOpenedBy().getId().equals(principal.getUserId());
		if (!party) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Case not found");
		}
		return hrCase;
	}

	private HrCaseResponse detail(HrCase hrCase, PlatformPrincipal principal) {
		boolean admin = admin(principal);
		List<HrCaseResponse> tasks = caseRepository.findByParentIdOrderByCreatedAtAsc(hrCase.getId()).stream()
				.map(task -> detailWithoutChildren(task, admin))
				.toList();
		return new HrCaseResponse(
				hrCase.getId(),
				hrCase.getCaseNumber(),
				hrCase.getSubject(),
				hrCase.getDescription(),
				hrCase.getState(),
				hrCase.getCenter(),
				hrCase.isRestricted(),
				hrCase.getService() == null ? null : hrCase.getService().getName(),
				hrCase.getOpenedFor().getDisplayName(),
				hrCase.getOpenedBy().getDisplayName(),
				hrCase.getCreatedAt(),
				tasks,
				notes(hrCase.getId(), admin)
		);
	}

	private HrCaseResponse detailWithoutChildren(HrCase hrCase, boolean admin) {
		return new HrCaseResponse(
				hrCase.getId(),
				hrCase.getCaseNumber(),
				hrCase.getSubject(),
				hrCase.getDescription(),
				hrCase.getState(),
				hrCase.getCenter(),
				hrCase.isRestricted(),
				null,
				hrCase.getOpenedFor().getDisplayName(),
				hrCase.getOpenedBy().getDisplayName(),
				hrCase.getCreatedAt(),
				List.of(),
				notes(hrCase.getId(), admin)
		);
	}

	private List<HrNoteResponse> notes(UUID caseId, boolean admin) {
		return noteRepository.findByHrCaseIdOrderByCreatedAtAsc(caseId).stream()
				.filter(note -> admin || note.getKind().equals("COMMENT"))
				.map(note -> new HrNoteResponse(
						note.getId(),
						note.getKind(),
						note.getBody(),
						note.getAuthor().getDisplayName(),
						note.getCreatedAt()
				))
				.toList();
	}

	private HrCaseSummary summary(HrCase hrCase) {
		return new HrCaseSummary(
				hrCase.getId(),
				hrCase.getCaseNumber(),
				hrCase.getSubject(),
				hrCase.getState(),
				hrCase.getCenter(),
				hrCase.getService() == null ? null : hrCase.getService().getName(),
				hrCase.getOpenedFor().getDisplayName()
		);
	}

	private PlatformUser currentUser(PlatformPrincipal principal) {
		return userRepository.findById(principal.getUserId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required"));
	}

	private void requireInstalled(PlatformPrincipal principal) {
		if (!installedRepository.existsByInstanceIdAndCode(principal.getInstanceId(), "HRSD")) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "HR Service Delivery is not installed");
		}
		moduleAccess.require(principal, "HRSD");
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!admin(principal)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the client admin can do this");
		}
	}

	private boolean admin(PlatformPrincipal principal) {
		return "ADMIN".equals(principal.getRole());
	}

}
