package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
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
@RequestMapping("/api/tables/{tableId}/form-templates")
public class FormTemplateController {

	private final FormTemplateService formTemplateService;

	public FormTemplateController(FormTemplateService formTemplateService) {
		this.formTemplateService = formTemplateService;
	}

	@GetMapping
	public List<FormTemplateResponse> list(Authentication authentication, @PathVariable UUID tableId) {
		return formTemplateService.list(principal(authentication), tableId);
	}

	@PostMapping
	public FormTemplateResponse create(
			Authentication authentication,
			@PathVariable UUID tableId,
			@RequestBody SaveFormTemplateRequest request
	) {
		return formTemplateService.create(principal(authentication), tableId, request);
	}

	@DeleteMapping("/{templateId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID templateId
	) {
		formTemplateService.delete(principal(authentication), tableId, templateId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication != null && authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
