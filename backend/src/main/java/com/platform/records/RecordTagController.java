package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tables/{tableId}")
public class RecordTagController {

	private final RecordTagService recordTagService;

	public RecordTagController(RecordTagService recordTagService) {
		this.recordTagService = recordTagService;
	}

	@GetMapping("/tags")
	public RecordTagMapResponse map(Authentication authentication, @PathVariable UUID tableId) {
		return recordTagService.map(principal(authentication), tableId);
	}

	@GetMapping("/records/{recordId}/tags")
	public List<RecordTagResponse> forRecord(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId
	) {
		return recordTagService.forRecord(principal(authentication), tableId, recordId);
	}

	@PostMapping("/records/{recordId}/tags")
	public RecordTagResponse add(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId,
			@Valid @RequestBody SaveRecordTagRequest request
	) {
		return recordTagService.add(principal(authentication), tableId, recordId, request);
	}

	@DeleteMapping("/records/{recordId}/tags/{tagId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void remove(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId,
			@PathVariable UUID tagId
	) {
		recordTagService.remove(principal(authentication), tableId, recordId, tagId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication != null && authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}
}
