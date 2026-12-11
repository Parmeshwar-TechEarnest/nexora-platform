package com.platform.reports;

import com.platform.auth.PlatformPrincipal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

	private final ReportService reportService;

	public ReportController(ReportService reportService) {
		this.reportService = reportService;
	}

	@GetMapping
	public List<ReportSummaryResponse> list(Authentication authentication) {
		return reportService.list(principal(authentication));
	}

	@PostMapping
	public ReportSummaryResponse create(Authentication authentication, @RequestBody CreateReportRequest request) {
		return reportService.create(principal(authentication), request);
	}

	@GetMapping("/{reportId}")
	public ReportRunResponse open(Authentication authentication, @PathVariable UUID reportId) {
		return reportService.open(principal(authentication), reportId);
	}

	@GetMapping("/{reportId}/export.csv")
	public ResponseEntity<byte[]> export(Authentication authentication, @PathVariable UUID reportId) {
		byte[] body = reportService.exportCsv(principal(authentication), reportId);
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"report-" + reportId + ".csv\"")
				.contentType(new MediaType("text", "csv"))
				.body(body);
	}

	@DeleteMapping("/{reportId}")
	public void delete(Authentication authentication, @PathVariable UUID reportId) {
		reportService.delete(principal(authentication), reportId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
