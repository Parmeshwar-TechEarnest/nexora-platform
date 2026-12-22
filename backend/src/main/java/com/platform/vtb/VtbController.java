package com.platform.vtb;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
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

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/vtb")
public class VtbController {

	private final VtbService vtbService;

	public VtbController(VtbService vtbService) {
		this.vtbService = vtbService;
	}

	@GetMapping
	public List<VtbResponses.BoardResponse> list(Authentication authentication) {
		return vtbService.list(principal(authentication));
	}

	@PostMapping
	public VtbResponses.BoardResponse create(
			Authentication authentication,
			@Valid @RequestBody VtbRequests.CreateBoardRequest request
	) {
		return vtbService.create(principal(authentication), request);
	}

	@GetMapping("/{boardId}/cards")
	public VtbResponses.BoardCardsResponse cards(
			Authentication authentication,
			@PathVariable UUID boardId
	) {
		return vtbService.cards(principal(authentication), boardId);
	}

	@PatchMapping("/{boardId}/cards/{recordId}")
	public VtbResponses.BoardCardsResponse moveCard(
			Authentication authentication,
			@PathVariable UUID boardId,
			@PathVariable UUID recordId,
			@Valid @RequestBody VtbRequests.MoveCardRequest request
	) {
		return vtbService.moveCard(principal(authentication), boardId, recordId, request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}
}
