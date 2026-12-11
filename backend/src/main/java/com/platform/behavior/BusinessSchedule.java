package com.platform.behavior;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

public final class BusinessSchedule {

	private static final int OPEN = 9;
	private static final int CLOSE = 17;

	private BusinessSchedule() {
	}

	public static Instant breachAt(Instant start, int durationMinutes, String schedule, long pausedSeconds) {
		int minutes = Math.max(durationMinutes, 0);
		Instant due = "BUSINESS".equals(schedule) ? addBusinessMinutes(start, minutes) : start.plus(Duration.ofMinutes(minutes));
		return due.plusSeconds(Math.max(pausedSeconds, 0));
	}

	static Instant addBusinessMinutes(Instant start, int minutes) {
		if (minutes <= 0) {
			return start;
		}
		ZonedDateTime cursor = align(start.atZone(ZoneOffset.UTC));
		int left = minutes;
		while (left > 0) {
			ZonedDateTime close = cursor.withHour(CLOSE).withMinute(0).withSecond(0).withNano(0);
			long available = Duration.between(cursor, close).toMinutes();
			if (available <= 0) {
				cursor = align(cursor.plusMinutes(1));
				continue;
			}
			long take = Math.min(available, left);
			cursor = cursor.plusMinutes(take);
			left -= (int) take;
			if (left > 0) {
				cursor = align(cursor);
			}
		}
		return cursor.toInstant();
	}

	private static ZonedDateTime align(ZonedDateTime value) {
		ZonedDateTime cursor = value;
		if (closed(cursor)) {
			cursor = nextOpen(cursor);
		}
		if (cursor.getHour() < OPEN) {
			return cursor.withHour(OPEN).withMinute(0).withSecond(0).withNano(0);
		}
		return cursor;
	}

	private static boolean closed(ZonedDateTime value) {
		DayOfWeek day = value.getDayOfWeek();
		if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
			return true;
		}
		return value.getHour() > CLOSE || (value.getHour() == CLOSE && value.getMinute() > 0) || value.getHour() == CLOSE;
	}

	private static ZonedDateTime nextOpen(ZonedDateTime value) {
		ZonedDateTime cursor = value.plusDays(1).withHour(OPEN).withMinute(0).withSecond(0).withNano(0);
		while (cursor.getDayOfWeek() == DayOfWeek.SATURDAY || cursor.getDayOfWeek() == DayOfWeek.SUNDAY) {
			cursor = cursor.plusDays(1);
		}
		return cursor;
	}

}
