package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/tables/{tableId}/records")
public class ListBulkActionController {

	private final ListBulkActionService listBulkActionService;

	public ListBulkActionController(ListBulkActionService listBulkActionService) {
		this.listBulkActionService = listBulkActionService;
	}

	@PostMapping("/actions")
	public BulkListActionResponse run(
			Authentication authentication,
			@PathVariable UUID tableId,
			@RequestBody BulkListActionRequest request
	) {
		return listBulkActionService.run(principal(authentication), tableId, request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication != null && authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
