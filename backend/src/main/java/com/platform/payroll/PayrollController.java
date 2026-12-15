package com.platform.payroll;

import com.platform.auth.PlatformPrincipal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/payroll")
public class PayrollController {

	private final PayrollService payrollService;

	public PayrollController(PayrollService payrollService) {
		this.payrollService = payrollService;
	}

	@PostMapping("/periods/{periodId}/generate")
	public PayrollGenerateResponse generate(Authentication authentication, @PathVariable UUID periodId) {
		return payrollService.generate(principal(authentication), periodId);
	}

	@GetMapping("/periods/{periodId}/export.csv")
	public ResponseEntity<byte[]> export(Authentication authentication, @PathVariable UUID periodId) {
		PlatformPrincipal principal = principal(authentication);
		byte[] body = payrollService.exportCsv(principal, periodId);
		String fileName = payrollService.exportFileName(principal, periodId);
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
				.contentType(new MediaType("text", "csv"))
				.body(body);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
