package com.platform.jobs;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.ScheduledJob;
import com.platform.domain.ScheduledJobRepository;
import com.platform.domain.ScheduledJobRun;
import com.platform.domain.ScheduledJobRunRepository;
import com.platform.hris.HrisPullService;
import com.platform.properties.PropertyService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class JobService {

	private static final String DAILY = "DAILY";
	private static final String EVERY_MINUTES = "EVERY_MINUTES";
	private static final String RECORD_RUN = "RECORD_RUN";
	private static final String WRITE_PROPERTY = "WRITE_PROPERTY";
	private static final String HRIS_PULL = "HRIS_PULL";
	private static final int HISTORY_LIMIT = 20;

	private final ScheduledJobRepository jobs;
	private final ScheduledJobRunRepository runs;
	private final PropertyService propertyService;
	private final HrisPullService hrisPullService;

	public JobService(
			ScheduledJobRepository jobs,
			ScheduledJobRunRepository runs,
			PropertyService propertyService,
			HrisPullService hrisPullService
	) {
		this.jobs = jobs;
		this.runs = runs;
		this.propertyService = propertyService;
		this.hrisPullService = hrisPullService;
	}

	@Transactional(readOnly = true)
	public List<JobResponse> list(PlatformPrincipal principal) {
		requireAdmin(principal);
		return jobs.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(this::toResponse)
				.toList();
	}

	@Transactional
	public JobResponse create(PlatformPrincipal principal, CreateJobRequest request) {
		requireAdmin(principal);
		String name = request == null || request.name() == null ? "" : request.name().trim();
		if (name.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
		}
		if (name.length() > 80) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name must be 80 characters or fewer");
		}
		String scheduleKind = normalizeSchedule(request == null ? null : request.scheduleKind());
		String action = normalizeAction(request == null ? null : request.action());
		String actionDetail = request == null || request.actionDetail() == null ? "" : request.actionDetail().trim();
		int hour = 0;
		int minute = 0;
		Integer everyMinutes = null;
		if (DAILY.equals(scheduleKind)) {
			Integer requestedHour = request == null ? null : request.hour();
			Integer requestedMinute = request == null ? null : request.minute();
			if (requestedHour == null || requestedHour < 0 || requestedHour > 23) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hour must be from 0 to 23");
			}
			if (requestedMinute == null || requestedMinute < 0 || requestedMinute > 59) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Minute must be from 0 to 59");
			}
			hour = requestedHour;
			minute = requestedMinute;
		} else {
			Integer requested = request == null ? null : request.everyMinutes();
			if (requested == null || requested < 1 || requested > 1440) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Minutes must be from 1 to 1440");
			}
			everyMinutes = requested;
		}
		if (WRITE_PROPERTY.equals(action)) {
			if (actionDetail.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a property name for the action");
			}
			if (!actionDetail.toLowerCase(Locale.ROOT).matches("[a-z][a-z0-9.]{1,79}")) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A property name uses lowercase letters, digits, and dots");
			}
			actionDetail = actionDetail.toLowerCase(Locale.ROOT);
		} else if (HRIS_PULL.equals(action)) {
			if (actionDetail.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the HRIS connector id for the pull");
			}
			try {
				actionDetail = UUID.fromString(actionDetail).toString();
			} catch (IllegalArgumentException failure) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the HRIS connector id for the pull");
			}
		} else {
			actionDetail = "";
		}
		ScheduledJob job = new ScheduledJob();
		job.setId(UUID.randomUUID());
		job.setInstanceId(principal.getInstanceId());
		job.setName(name);
		job.setHour(hour);
		job.setMinute(minute);
		job.setScheduleKind(scheduleKind);
		job.setEveryMinutes(everyMinutes);
		job.setActionCode(action);
		job.setActionDetail(actionDetail.isBlank() ? null : actionDetail);
		job.setCreatedAt(Instant.now());
		jobs.save(job);
		return toResponse(job);
	}

	@Transactional
	public JobResponse runNow(PlatformPrincipal principal, UUID jobId) {
		requireAdmin(principal);
		ScheduledJob job = owned(principal, jobId);
		execute(job, Instant.now());
		return toResponse(job);
	}

	@Transactional
	public void runDue(Instant now) {
		LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
		LocalTime time = now.atZone(ZoneOffset.UTC).toLocalTime();
		for (ScheduledJob job : jobs.findAll()) {
			if (!isDue(job, now, today, time)) {
				continue;
			}
			execute(job, now);
		}
	}

	private void execute(ScheduledJob job, Instant now) {
		boolean succeeded = true;
		String detail = "Recorded the run";
		try {
			detail = perform(job, now);
		} catch (RuntimeException failure) {
			succeeded = false;
			detail = failure.getMessage() == null || failure.getMessage().isBlank()
					? "The job action failed"
					: trim(failure.getMessage(), 200);
		}
		ScheduledJobRun run = new ScheduledJobRun();
		run.setId(UUID.randomUUID());
		run.setJobId(job.getId());
		run.setJobName(job.getName());
		run.setRanAt(now);
		run.setSucceeded(succeeded);
		run.setDetail(detail);
		runs.save(run);
	}

	private boolean isDue(ScheduledJob job, Instant now, LocalDate today, LocalTime time) {
		String kind = job.getScheduleKind() == null || job.getScheduleKind().isBlank() ? DAILY : job.getScheduleKind();
		List<ScheduledJobRun> history = runs.findByJobIdOrderByRanAtDesc(job.getId());
		if (EVERY_MINUTES.equals(kind)) {
			Integer every = job.getEveryMinutes();
			if (every == null || every < 1) {
				return false;
			}
			if (history.isEmpty()) {
				return true;
			}
			Instant last = history.get(0).getRanAt();
			return !Duration.between(last, now).isNegative() && Duration.between(last, now).toMinutes() >= every;
		}
		LocalTime due = LocalTime.of(job.getHour(), job.getMinute());
		if (time.isBefore(due)) {
			return false;
		}
		return history.stream().noneMatch(run ->
				run.isSucceeded() && run.getRanAt().atZone(ZoneOffset.UTC).toLocalDate().equals(today));
	}

	private String perform(ScheduledJob job, Instant now) {
		String action = job.getActionCode() == null || job.getActionCode().isBlank() ? RECORD_RUN : job.getActionCode();
		if (WRITE_PROPERTY.equals(action)) {
			String property = job.getActionDetail() == null ? "" : job.getActionDetail().trim();
			if (property.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a property name for the action");
			}
			String value = now.toString();
			propertyService.apply(job.getInstanceId(), property, value, "Updated by a scheduled job");
			return "Wrote " + property + " = " + value;
		}
		if (HRIS_PULL.equals(action)) {
			String connector = job.getActionDetail() == null ? "" : job.getActionDetail().trim();
			if (connector.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the HRIS connector id for the pull");
			}
			return hrisPullService.pullForJob(job.getInstanceId(), UUID.fromString(connector));
		}
		return "Recorded the run";
	}

	private String normalizeSchedule(String value) {
		String kind = value == null || value.isBlank() ? DAILY : value.trim().toUpperCase(Locale.ROOT);
		if (!DAILY.equals(kind) && !EVERY_MINUTES.equals(kind)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a schedule");
		}
		return kind;
	}

	private String normalizeAction(String value) {
		String action = value == null || value.isBlank() ? RECORD_RUN : value.trim().toUpperCase(Locale.ROOT);
		if (!RECORD_RUN.equals(action) && !WRITE_PROPERTY.equals(action) && !HRIS_PULL.equals(action)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an action");
		}
		return action;
	}

	private ScheduledJob owned(PlatformPrincipal principal, UUID jobId) {
		ScheduledJob job = jobs.findById(jobId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));
		if (!job.getInstanceId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
		}
		return job;
	}

	private JobResponse toResponse(ScheduledJob job) {
		List<ScheduledJobRun> history = runs.findTop20ByJobIdOrderByRanAtDesc(job.getId());
		List<JobRunResponse> recent = history.stream()
				.map(run -> new JobRunResponse(run.getId(), run.getJobName(), run.getRanAt(), run.isSucceeded(), run.getDetail()))
				.toList();
		Instant lastRanAt = history.isEmpty() ? null : history.get(0).getRanAt();
		Boolean lastSucceeded = history.isEmpty() ? null : history.get(0).isSucceeded();
		String kind = job.getScheduleKind() == null || job.getScheduleKind().isBlank() ? DAILY : job.getScheduleKind();
		String action = job.getActionCode() == null || job.getActionCode().isBlank() ? RECORD_RUN : job.getActionCode();
		return new JobResponse(
				job.getId(),
				job.getName(),
				kind,
				job.getHour(),
				job.getMinute(),
				job.getEveryMinutes(),
				action,
				job.getActionDetail(),
				lastRanAt,
				lastSucceeded,
				runs.countByJobIdAndSucceededFalse(job.getId()),
				recent
		);
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can open jobs");
		}
	}

	private static String trim(String value, int max) {
		return value.length() <= max ? value : value.substring(0, max);
	}

}
