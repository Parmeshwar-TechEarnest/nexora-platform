package com.platform.jobs;

import com.platform.behavior.BehaviorService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@ConditionalOnProperty(name = "platform.jobs.enabled", matchIfMissing = true)
public class JobRunner {

	private final JobService jobService;
	private final BehaviorService behaviorService;

	public JobRunner(JobService jobService, BehaviorService behaviorService) {
		this.jobService = jobService;
		this.behaviorService = behaviorService;
	}

	@Scheduled(initialDelay = 15_000, fixedRate = 60_000)
	public void tick() {
		Instant now = Instant.now();
		jobService.runDue(now);
		behaviorService.markDueBreaches(now);
		behaviorService.runDueScheduledFlows(now);
	}

}
