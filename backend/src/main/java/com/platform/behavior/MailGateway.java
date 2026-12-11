package com.platform.behavior;

import com.platform.properties.PropertyService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class MailGateway {

	private final ObjectProvider<JavaMailSender> senders;
	private final PropertyService properties;
	private final String from;

	public MailGateway(
			ObjectProvider<JavaMailSender> senders,
			PropertyService properties,
			@Value("${platform.mail.from:notifications@localhost}") String from
	) {
		this.senders = senders;
		this.properties = properties;
		this.from = from;
	}

	public boolean deliver(UUID instanceId, String to, String subject, String body) {
		JavaMailSender sender = senders.getIfAvailable();
		if (sender == null || to == null || to.isBlank() || !properties.enabled(instanceId, PropertyService.MAIL_ENABLED)) {
			return false;
		}
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(properties.value(instanceId, PropertyService.MAIL_FROM, from));
		message.setTo(to);
		message.setSubject(subject == null ? "" : subject);
		message.setText(body == null ? "" : body);
		try {
			sender.send(message);
			return true;
		} catch (MailException exception) {
			return false;
		}
	}

}
