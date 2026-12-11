package com.platform.behavior;

import com.platform.properties.PropertyService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BehaviorClockTest {

	@Test
	void aBusinessDaySkipsNightsAndWeekends() {
		Instant friday = Instant.parse("2026-11-27T16:00:00Z");
		assertEquals(Instant.parse("2026-11-30T10:00:00Z"), BusinessSchedule.breachAt(friday, 120, "BUSINESS", 0));
		Instant saturday = Instant.parse("2026-11-28T12:00:00Z");
		assertEquals(Instant.parse("2026-11-30T10:00:00Z"), BusinessSchedule.breachAt(saturday, 60, "BUSINESS", 0));
		Instant start = Instant.parse("2026-11-25T10:00:00Z");
		assertEquals(start.plusSeconds(90 * 60), BusinessSchedule.breachAt(start, 90, "CLOCK", 0));
		assertEquals(friday, BusinessSchedule.breachAt(friday, 0, "BUSINESS", 0));
	}

	@Test
	void mailSendsOnlyWhenASenderIsConfigured() {
		@SuppressWarnings("unchecked")
		ObjectProvider<JavaMailSender> senders = mock(ObjectProvider.class);
		PropertyService properties = mock(PropertyService.class);
		when(properties.enabled(any(), eq(PropertyService.MAIL_ENABLED))).thenReturn(true);
		when(properties.value(any(), eq(PropertyService.MAIL_FROM), any())).thenReturn("notifications@localhost");
		MailGateway gateway = new MailGateway(senders, properties, "notifications@localhost");
		UUID instance = UUID.randomUUID();
		when(senders.getIfAvailable()).thenReturn(null);
		assertFalse(gateway.deliver(instance, "host@example.com", "Expect Ada", "Ada is coming"));

		JavaMailSender sender = mock(JavaMailSender.class);
		when(senders.getIfAvailable()).thenReturn(sender);
		assertTrue(gateway.deliver(instance, "host@example.com", "Expect Ada", "Ada is coming"));
		verify(sender).send(any(SimpleMailMessage.class));

		when(properties.enabled(any(), eq(PropertyService.MAIL_ENABLED))).thenReturn(false);
		assertFalse(gateway.deliver(instance, "host@example.com", "Expect Ada", "Ada is coming"));
		verify(sender, times(1)).send(any(SimpleMailMessage.class));
	}

}
