package com.platform.auth;

import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RequestLimitService {

	private final CustomerInstanceRepository instanceRepository;
	private final ConcurrentHashMap<UUID, Counter> counts = new ConcurrentHashMap<>();

	public RequestLimitService(CustomerInstanceRepository instanceRepository) {
		this.instanceRepository = instanceRepository;
	}

	public String consume(UUID instanceId, Instant now) {
		CustomerInstance instance = instanceRepository.findById(instanceId).orElse(null);
		if (instance == null || instance.getRequestsPerMinute() == null) {
			return null;
		}
		int limit = instance.getRequestsPerMinute();
		long minute = now.getEpochSecond() / 60;
		int[] seen = new int[1];
		counts.compute(instanceId, (id, current) -> {
			if (current == null || current.minute != minute) {
				current = new Counter();
				current.minute = minute;
			}
			current.count++;
			seen[0] = current.count;
			return current;
		});
		if (seen[0] > limit) {
			return "This company can make " + limit + " requests a minute";
		}
		return null;
	}

	private static final class Counter {
		private long minute;
		private int count;
	}

}
