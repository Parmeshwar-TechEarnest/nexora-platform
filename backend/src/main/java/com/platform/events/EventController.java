package com.platform.events;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.EventQueueItem;
import com.platform.domain.EventQueueItemRepository;
import com.platform.domain.EventRegistryEntry;
import com.platform.domain.EventRegistryEntryRepository;
import com.platform.domain.ScriptAction;
import com.platform.domain.ScriptActionRepository;
import com.platform.scripts.ScriptEngineService;
import com.platform.scripts.ScriptRequests;
import com.platform.scripts.ScriptResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/events")
public class EventController {

	private final EventRegistryEntryRepository registry;
	private final EventQueueItemRepository queue;
	private final ScriptActionRepository actions;
	private final ScriptEngineService scriptEngine;

	public EventController(
			EventRegistryEntryRepository registry,
			EventQueueItemRepository queue,
			ScriptActionRepository actions,
			ScriptEngineService scriptEngine
	) {
		this.registry = registry;
		this.queue = queue;
		this.actions = actions;
		this.scriptEngine = scriptEngine;
	}

	@GetMapping("/registry")
	public List<EventRegistryEntry> listRegistry(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		return registry.findByInstanceIdOrderByEventNameAsc(principal.getInstanceId());
	}

	@PostMapping("/registry")
	public EventRegistryEntry register(Authentication authentication, @Valid @RequestBody RegisterEventRequest request) {
		PlatformPrincipal principal = requireAdmin(authentication);
		EventRegistryEntry entry = new EventRegistryEntry();
		entry.setId(UUID.randomUUID());
		entry.setInstanceId(principal.getInstanceId());
		entry.setEventName(request.eventName().trim());
		entry.setTableName(request.tableName() == null ? "" : request.tableName().trim());
		entry.setDescription(request.description() == null ? "" : request.description().trim());
		entry.setCreatedAt(Instant.now());
		return registry.save(entry);
	}

	@GetMapping("/script-actions")
	public List<ScriptAction> listActions(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		return actions.findByInstanceIdOrderByNameAsc(principal.getInstanceId());
	}

	@PostMapping("/script-actions")
	public ScriptAction createAction(Authentication authentication, @Valid @RequestBody CreateScriptActionRequest request) {
		PlatformPrincipal principal = requireAdmin(authentication);
		ScriptAction action = new ScriptAction();
		action.setId(UUID.randomUUID());
		action.setInstanceId(principal.getInstanceId());
		action.setName(request.name().trim());
		action.setEventName(request.eventName().trim());
		action.setScript(request.script());
		action.setActive(true);
		action.setCreatedAt(Instant.now());
		return actions.save(action);
	}

	@GetMapping("/queue")
	public List<EventQueueItem> listQueue(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		return queue.findTop50ByInstanceIdOrderByCreatedAtDesc(principal.getInstanceId());
	}

	@PostMapping("/queue")
	public EventQueueItem enqueue(Authentication authentication, @Valid @RequestBody EnqueueEventRequest request) {
		PlatformPrincipal principal = requireAdmin(authentication);
		EventQueueItem item = new EventQueueItem();
		item.setId(UUID.randomUUID());
		item.setInstanceId(principal.getInstanceId());
		item.setEventName(request.eventName().trim());
		item.setTableName(request.tableName() == null ? "" : request.tableName().trim());
		item.setRecordId(request.recordId());
		item.setParm1(request.parm1() == null ? "" : request.parm1().trim());
		item.setParm2(request.parm2() == null ? "" : request.parm2().trim());
		item.setState("READY");
		item.setCreatedAt(Instant.now());
		return queue.save(item);
	}

	@PostMapping("/queue/process")
	public ProcessResponse processQueue(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		List<EventQueueItem> ready = queue.findByInstanceIdAndStateOrderByCreatedAtAsc(principal.getInstanceId(), "READY");
		int processed = 0;
		int failed = 0;
		for (EventQueueItem item : ready) {
			List<ScriptAction> matching = actions.findByInstanceIdAndEventNameAndActiveTrue(principal.getInstanceId(), item.getEventName());
			boolean ok = true;
			String err = "";
			for (ScriptAction action : matching) {
				ScriptResponses.RunScriptResponse res = scriptEngine.run(
						principal,
						new ScriptRequests.RunScriptRequest(action.getScript(), action.getName())
				);
				if (!res.success()) {
					ok = false;
					err = res.error();
					break;
				}
			}
			item.setProcessedAt(Instant.now());
			item.setState(ok ? "PROCESSED" : "FAILED");
			item.setErrorMessage(err);
			queue.save(item);
			if (ok) processed++; else failed++;
		}
		return new ProcessResponse(processed, failed);
	}

	private PlatformPrincipal requireAdmin(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal
				&& "ADMIN".equalsIgnoreCase(platformPrincipal.getRole())) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
	}

	public record RegisterEventRequest(@NotBlank String eventName, String tableName, String description) {}
	public record CreateScriptActionRequest(@NotBlank String name, @NotBlank String eventName, @NotBlank String script) {}
	public record EnqueueEventRequest(@NotBlank String eventName, String tableName, UUID recordId, String parm1, String parm2) {}
	public record ProcessResponse(int processed, int failed) {}
}
