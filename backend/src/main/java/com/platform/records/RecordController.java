package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tables/{tableId}/records")
public class RecordController {

	private final RecordService recordService;
	private final AttachmentService attachmentService;
	private final DocumentService documentService;

	public RecordController(RecordService recordService, AttachmentService attachmentService, DocumentService documentService) {
		this.recordService = recordService;
		this.attachmentService = attachmentService;
		this.documentService = documentService;
	}

	@GetMapping
	public List<RecordResponse> list(Authentication authentication, @PathVariable UUID tableId) {
		return recordService.list(principal(authentication), tableId);
	}

	@GetMapping("/{recordId}")
	public RecordResponse get(Authentication authentication, @PathVariable UUID tableId, @PathVariable UUID recordId) {
		return recordService.get(principal(authentication), tableId, recordId);
	}

	@PostMapping
	public RecordResponse create(
			Authentication authentication,
			@PathVariable UUID tableId,
			@Valid @RequestBody SaveRecordRequest request
	) {
		return recordService.create(principal(authentication), tableId, request);
	}

	@PutMapping("/{recordId}")
	public RecordResponse update(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId,
			@Valid @RequestBody SaveRecordRequest request
	) {
		return recordService.update(principal(authentication), tableId, recordId, request);
	}

	@DeleteMapping("/{recordId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(Authentication authentication, @PathVariable UUID tableId, @PathVariable UUID recordId) {
		recordService.delete(principal(authentication), tableId, recordId);
	}

	@PostMapping("/{recordId}/documents")
	public RecordResponse generate(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId,
			@Valid @RequestBody GenerateDocumentRequest request
	) {
		return documentService.generate(principal(authentication), tableId, recordId, request.templateId());
	}

	@GetMapping(value = "/{recordId}/letter", produces = MediaType.TEXT_HTML_VALUE)
	public ResponseEntity<String> printLetter(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId
	) {
		String html = documentService.printHtml(principal(authentication), tableId, recordId);
		String fileName = "letter-" + recordId + ".html";
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(fileName).build().toString())
				.contentType(MediaType.TEXT_HTML)
				.body(html);
	}

	@GetMapping("/{recordId}/history")
	public List<AuditResponse> history(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId
	) {
		return recordService.history(principal(authentication), tableId, recordId);
	}

	@GetMapping("/{recordId}/attachments")
	public List<AttachmentResponse> attachments(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId
	) {
		return attachmentService.list(principal(authentication), tableId, recordId);
	}

	@PostMapping(value = "/{recordId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public AttachmentResponse upload(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId,
			@RequestParam("file") MultipartFile file
	) {
		return attachmentService.store(principal(authentication), tableId, recordId, file);
	}

	@GetMapping("/{recordId}/attachments/{attachmentId}")
	public ResponseEntity<byte[]> download(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId,
			@PathVariable UUID attachmentId
	) {
		var attachment = attachmentService.open(principal(authentication), tableId, recordId, attachmentId);
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(attachment.getFileName()).build().toString())
				.contentType(MediaType.parseMediaType(attachment.getContentType()))
				.body(attachment.getContent());
	}

	@DeleteMapping("/{recordId}/attachments/{attachmentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteAttachment(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId,
			@PathVariable UUID attachmentId
	) {
		attachmentService.delete(principal(authentication), tableId, recordId, attachmentId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
