package com.platform.behavior;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.BusinessCalendar;
import com.platform.domain.BusinessCalendarRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/calendars")
public class BusinessCalendarController {

	private final BusinessCalendarRepository calendars;

	public BusinessCalendarController(BusinessCalendarRepository calendars) {
		this.calendars = calendars;
	}

	@GetMapping
	public List<BusinessCalendar> list(Authentication authentication) {
		PlatformPrincipal principal = principal(authentication);
		return calendars.findByInstanceIdOrderByNameAsc(principal.getInstanceId());
	}

	@PostMapping
	public BusinessCalendar create(
			Authentication authentication,
			@Valid @RequestBody CreateCalendarRequest request
	) {
		PlatformPrincipal principal = principal(authentication);
		if (!"ADMIN".equalsIgnoreCase(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
		}
		BusinessCalendar cal = new BusinessCalendar();
		cal.setId(UUID.randomUUID());
		cal.setInstanceId(principal.getInstanceId());
		cal.setName(request.name().trim());
		cal.setTimezone(request.timezone() == null || request.timezone().isBlank() ? "UTC" : request.timezone().trim());
		cal.setWorkDays(request.workDays() == null || request.workDays().isBlank() ? "MON,TUE,WED,THU,FRI" : request.workDays().trim().toUpperCase());
		cal.setStartHour(request.startHour() <= 0 ? 9 : request.startHour());
		cal.setEndHour(request.endHour() <= cal.getStartHour() ? 17 : request.endHour());
		cal.setHolidaysCsv(request.holidaysCsv() == null ? "" : request.holidaysCsv().trim());
		cal.setCreatedAt(Instant.now());
		return calendars.save(cal);
	}

	@PostMapping("/calculate")
	public CalculateResponse calculate(
			Authentication authentication,
			@Valid @RequestBody CalculateRequest request
	) {
		PlatformPrincipal principal = principal(authentication);
		BusinessCalendar cal = calendars.findByIdAndInstanceId(request.calendarId(), principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Calendar not found"));

		ZoneId zone = ZoneId.of(cal.getTimezone());
		Set<String> workDays = Arrays.stream(cal.getWorkDays().split(","))
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.collect(Collectors.toSet());
		Set<LocalDate> holidays = Arrays.stream(cal.getHolidaysCsv().split(","))
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.map(LocalDate::parse)
				.collect(Collectors.toSet());

		ZonedDateTime cursor = Instant.parse(request.startIso()).atZone(zone);
		int remaining = Math.max(1, request.durationMinutes());
		int guard = 0;
		while (remaining > 0 && guard < 100000) {
			guard++;
			String dayCode = shortDay(cursor.getDayOfWeek());
			if (workDays.contains(dayCode)
					&& !holidays.contains(cursor.toLocalDate())
					&& cursor.getHour() >= cal.getStartHour()
					&& cursor.getHour() < cal.getEndHour()) {
				remaining--;
			}
			cursor = cursor.plusMinutes(1);
		}
		return new CalculateResponse(cal.getName(), cursor.toInstant().toString());
	}

	private String shortDay(DayOfWeek dow) {
		return switch (dow) {
			case MONDAY -> "MON";
			case TUESDAY -> "TUE";
			case WEDNESDAY -> "WED";
			case THURSDAY -> "THU";
			case FRIDAY -> "FRI";
			case SATURDAY -> "SAT";
			case SUNDAY -> "SUN";
		};
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

	public record CreateCalendarRequest(
			@NotBlank String name,
			String timezone,
			String workDays,
			int startHour,
			int endHour,
			String holidaysCsv
	) {}

	public record CalculateRequest(
			@NotNull UUID calendarId,
			@NotBlank String startIso,
			int durationMinutes
	) {}

	public record CalculateResponse(String calendarName, String breachAtIso) {}
}
