package com.platform.flows;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/flows")
public class FlowDesignerController {

	private final FlowDesignerService flowDesignerService;

	public FlowDesignerController(FlowDesignerService flowDesignerService) {
		this.flowDesignerService = flowDesignerService;
	}

	@GetMapping
	public List<FlowResponses.FlowResponse> list(Authentication authentication) {
		return flowDesignerService.list(principal(authentication));
	}

	@GetMapping("/notifications")
	public List<FlowResponses.NotificationTemplate> notifications(Authentication authentication) {
		return flowDesignerService.notifications(principal(authentication));
	}

	@GetMapping("/slas")
	public List<FlowResponses.SlaTemplate> slas(Authentication authentication) {
		return flowDesignerService.slas(principal(authentication));
	}

	@PostMapping("/schedule/run")
	public FlowResponses.TriggerRunResponse runSchedule(Authentication authentication) {
		return flowDesignerService.runSchedule(principal(authentication));
	}

	@PostMapping("/inbound-email")
	public FlowResponses.InboundEmailResponse inboundEmail(
			Authentication authentication,
			@RequestBody FlowRequests.InboundEmailRequest request
	) {
		return flowDesignerService.inboundEmail(principal(authentication), request);
	}

	@GetMapping("/{flowId}")
	public FlowResponses.FlowResponse get(Authentication authentication, @PathVariable UUID flowId) {
		return flowDesignerService.get(principal(authentication), flowId);
	}

	@GetMapping("/{flowId}/errors")
	public List<FlowResponses.FlowErrorResponse> errors(Authentication authentication, @PathVariable UUID flowId) {
		return flowDesignerService.errors(principal(authentication), flowId);
	}

	@PostMapping("/{flowId}/test-run")
	public FlowResponses.FlowTestRunResponse testRun(
			Authentication authentication,
			@PathVariable UUID flowId,
			@Valid @RequestBody FlowRequests.TestRunRequest request
	) {
		return flowDesignerService.testRun(principal(authentication), flowId, request);
	}

	@PutMapping
	public FlowResponses.FlowResponse save(
			Authentication authentication,
			@Valid @RequestBody FlowRequests.SaveFlowRequest request
	) {
		return flowDesignerService.save(principal(authentication), request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
