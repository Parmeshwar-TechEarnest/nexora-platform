package com.platform.hr;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.AttendanceLog;
import com.platform.domain.AttendanceLogRepository;
import com.platform.domain.AttendanceRegularization;
import com.platform.domain.AttendanceRegularizationRepository;
import com.platform.domain.LeaveRequest;
import com.platform.domain.LeaveRequestRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/hr")
public class AttendanceLeaveController {

	private final AttendanceLogRepository attendanceLogs;
	private final LeaveRequestRepository leaveRequests;
	private final AttendanceRegularizationRepository regularizations;

	public AttendanceLeaveController(
			AttendanceLogRepository attendanceLogs,
			LeaveRequestRepository leaveRequests,
			AttendanceRegularizationRepository regularizations
	) {
		this.attendanceLogs = attendanceLogs;
		this.leaveRequests = leaveRequests;
		this.regularizations = regularizations;
	}

	@GetMapping("/attendance/history")
	public List<AttendanceLog> attendanceHistory(Authentication authentication) {
		PlatformPrincipal principal = principal(authentication);
		return attendanceLogs.findTop30ByInstanceIdAndUserIdOrderByWorkDateDesc(principal.getInstanceId(), principal.getUserId());
	}

	@PostMapping("/attendance/check-in")
	public AttendanceLog checkIn(
			Authentication authentication,
			@RequestBody(required = false) CheckInOutRequest request
	) {
		PlatformPrincipal principal = principal(authentication);
		LocalDate today = LocalDate.now();
		AttendanceLog log = attendanceLogs.findByInstanceIdAndUserIdAndWorkDate(principal.getInstanceId(), principal.getUserId(), today)
				.orElseGet(() -> {
					AttendanceLog entry = new AttendanceLog();
					entry.setId(UUID.randomUUID());
					entry.setInstanceId(principal.getInstanceId());
					entry.setUserId(principal.getUserId());
					entry.setUsername(principal.getUsername());
					entry.setWorkDate(today);
					return entry;
				});
		if (log.getCheckInAt() == null) {
			log.setCheckInAt(Instant.now());
			log.setStatus("CHECKED_IN");
			if (request != null) {
				if (request.workMode() != null && !request.workMode().isBlank()) {
					log.setWorkMode(request.workMode().trim().toUpperCase());
				}
				if (request.location() != null) {
					log.setCheckInLocation(request.location().trim());
				}
				log.setCheckInLat(request.latitude());
				log.setCheckInLng(request.longitude());
				if (request.note() != null && !request.note().isBlank()) {
					log.setNote(request.note().trim());
				}
			}
		}
		return attendanceLogs.save(log);
	}

	@PostMapping("/attendance/check-out")
	public AttendanceLog checkOut(
			Authentication authentication,
			@RequestBody(required = false) CheckInOutRequest request
	) {
		PlatformPrincipal principal = principal(authentication);
		LocalDate today = LocalDate.now();
		AttendanceLog log = attendanceLogs.findByInstanceIdAndUserIdAndWorkDate(principal.getInstanceId(), principal.getUserId(), today)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Check in first before checking out"));
		Instant now = Instant.now();
		log.setCheckOutAt(now);
		log.setStatus("CHECKED_OUT");
		if (request != null) {
			if (request.location() != null) {
				log.setCheckOutLocation(request.location().trim());
			}
			log.setCheckOutLat(request.latitude());
			log.setCheckOutLng(request.longitude());
			if (request.note() != null && !request.note().isBlank()) {
				String existing = log.getNote();
				log.setNote(existing.isBlank() ? request.note().trim() : existing + " | Out: " + request.note().trim());
			}
		}
		if (log.getCheckInAt() != null) {
			log.setTotalMinutes((int) Math.max(0, Duration.between(log.getCheckInAt(), now).toMinutes()));
		}
		return attendanceLogs.save(log);
	}

	@GetMapping("/leave")
	public List<LeaveRequest> listLeave(Authentication authentication) {
		PlatformPrincipal principal = principal(authentication);
		return leaveRequests.findTop50ByInstanceIdOrderByCreatedAtDesc(principal.getInstanceId());
	}

	@PostMapping("/leave")
	public LeaveRequest applyLeave(Authentication authentication, @Valid @RequestBody ApplyLeaveRequest request) {
		PlatformPrincipal principal = principal(authentication);
		LeaveRequest entity = new LeaveRequest();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setUserId(principal.getUserId());
		entity.setUsername(principal.getUsername());
		entity.setLeaveType(request.leaveType().trim().toUpperCase());
		entity.setStartDate(request.startDate());
		entity.setEndDate(request.endDate());
		entity.setReason(request.reason() == null ? "" : request.reason().trim());
		entity.setStatus("PENDING");
		entity.setCreatedAt(Instant.now());
		return leaveRequests.save(entity);
	}

	@PatchMapping("/leave/{id}")
	public LeaveRequest reviewLeave(
			Authentication authentication,
			@PathVariable UUID id,
			@Valid @RequestBody ReviewRequest request
	) {
		PlatformPrincipal principal = principal(authentication);
		LeaveRequest entity = leaveRequests.findByIdAndInstanceId(id, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Leave request not found"));
		entity.setStatus(request.status().trim().toUpperCase());
		entity.setReviewedBy(principal.getUsername());
		return leaveRequests.save(entity);
	}

	@GetMapping("/regularization")
	public List<AttendanceRegularization> listRegularizations(Authentication authentication) {
		PlatformPrincipal principal = principal(authentication);
		return regularizations.findTop50ByInstanceIdOrderByCreatedAtDesc(principal.getInstanceId());
	}

	@PostMapping("/regularization")
	public AttendanceRegularization requestRegularization(
			Authentication authentication,
			@Valid @RequestBody RegularizationRequest request
	) {
		PlatformPrincipal principal = principal(authentication);
		AttendanceRegularization entity = new AttendanceRegularization();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setUserId(principal.getUserId());
		entity.setUsername(principal.getUsername());
		entity.setWorkDate(request.workDate());
		entity.setRequestedCheckIn(request.requestedCheckIn().trim());
		entity.setRequestedCheckOut(request.requestedCheckOut().trim());
		entity.setReason(request.reason() == null ? "" : request.reason().trim());
		entity.setStatus("PENDING");
		entity.setCreatedAt(Instant.now());
		return regularizations.save(entity);
	}

	@PatchMapping("/regularization/{id}")
	public AttendanceRegularization reviewRegularization(
			Authentication authentication,
			@PathVariable UUID id,
			@Valid @RequestBody ReviewRequest request
	) {
		PlatformPrincipal principal = principal(authentication);
		AttendanceRegularization entity = regularizations.findByIdAndInstanceId(id, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Regularization request not found"));
		entity.setStatus(request.status().trim().toUpperCase());
		return regularizations.save(entity);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

	public record CheckInOutRequest(String workMode, String location, Double latitude, Double longitude, String note) {}
	public record ApplyLeaveRequest(@NotBlank String leaveType, @NotNull LocalDate startDate, @NotNull LocalDate endDate, String reason) {}
	public record RegularizationRequest(@NotNull LocalDate workDate, @NotBlank String requestedCheckIn, @NotBlank String requestedCheckOut, String reason) {}
	public record ReviewRequest(@NotBlank String status) {}
}
