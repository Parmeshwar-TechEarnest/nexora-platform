package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.AccessService;
import com.platform.catalog.CatalogService;
import com.platform.catalog.PhysicalTableStore;
import com.platform.domain.AccessOperation;
import com.platform.domain.Attachment;
import com.platform.domain.AttachmentRepository;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.PlatformUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AttachmentService {

	private static final int MAX_BYTES = 5 * 1024 * 1024;

	private final CatalogService catalogService;
	private final PhysicalTableStore physicalTableStore;
	private final AttachmentRepository attachmentRepository;
	private final PlatformUserRepository userRepository;
	private final AccessService accessService;

	public AttachmentService(
			CatalogService catalogService,
			PhysicalTableStore physicalTableStore,
			AttachmentRepository attachmentRepository,
			PlatformUserRepository userRepository,
			AccessService accessService
	) {
		this.catalogService = catalogService;
		this.physicalTableStore = physicalTableStore;
		this.attachmentRepository = attachmentRepository;
		this.userRepository = userRepository;
		this.accessService = accessService;
	}

	@Transactional
	public AttachmentResponse store(PlatformPrincipal principal, UUID tableId, UUID recordId, MultipartFile file) {
		DataTable table = readableRecord(principal, tableId, recordId);
		if (file == null || file.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a file");
		}
		if (file.getSize() > MAX_BYTES) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A file can be at most 5 MB");
		}
		byte[] content;
		try {
			content = file.getBytes();
		} catch (IOException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a file");
		}
		if (content.length == 0 || content.length > MAX_BYTES) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, content.length == 0 ? "Choose a file" : "A file can be at most 5 MB");
		}
		Integer limit = table.getApplication().getInstance().getStorageLimitMb();
		if (limit != null) {
			long used = attachmentRepository.sumByteSizeByInstanceId(table.getApplication().getInstance().getId());
			if (used + content.length > limit.longValue() * 1024 * 1024) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This company can store " + limit + " MB");
			}
		}
		Attachment attachment = new Attachment();
		attachment.setId(UUID.randomUUID());
		attachment.setTable(table);
		attachment.setRecordId(recordId);
		attachment.setFileName(fileName(file.getOriginalFilename()));
		String type = file.getContentType();
		attachment.setContentType(type == null || type.isBlank() ? "application/octet-stream" : type);
		attachment.setByteSize(content.length);
		attachment.setContent(content);
		attachment.setCreatedBy(userRepository.getReferenceById(principal.getUserId()));
		attachment.setCreatedAt(Instant.now());
		attachmentRepository.save(attachment);
		return response(attachment);
	}

	@Transactional(readOnly = true)
	public List<AttachmentResponse> list(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		readableRecord(principal, tableId, recordId);
		return attachmentRepository.findByTableIdAndRecordIdOrderByCreatedAtAsc(tableId, recordId).stream()
				.map(this::response)
				.toList();
	}

	@Transactional(readOnly = true)
	public Attachment open(PlatformPrincipal principal, UUID tableId, UUID recordId, UUID attachmentId) {
		readableRecord(principal, tableId, recordId);
		return owned(tableId, recordId, attachmentId);
	}

	@Transactional
	public void delete(PlatformPrincipal principal, UUID tableId, UUID recordId, UUID attachmentId) {
		writableRecord(principal, tableId, recordId);
		attachmentRepository.delete(owned(tableId, recordId, attachmentId));
	}

	private Attachment owned(UUID tableId, UUID recordId, UUID attachmentId) {
		Attachment attachment = attachmentRepository.findById(attachmentId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found"));
		if (!attachment.getTable().getId().equals(tableId) || !attachment.getRecordId().equals(recordId)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
		}
		return attachment;
	}

	private DataTable readableRecord(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		return requireRecord(principal, tableId, recordId, AccessOperation.READ);
	}

	private DataTable writableRecord(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		if (!accessService.can(principal, table, AccessOperation.WRITE)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot update this record");
		}
		return requireRecord(principal, tableId, recordId, AccessOperation.WRITE);
	}

	private DataTable requireRecord(PlatformPrincipal principal, UUID tableId, UUID recordId, AccessOperation operation) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		var record = physicalTableStore.require(table.getStorageName(), principal.getInstanceId(), recordId, fields);
		if (!accessService.canRow(principal, table, operation, record.values())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		return table;
	}

	private AttachmentResponse response(Attachment attachment) {
		return new AttachmentResponse(
				attachment.getId(),
				attachment.getFileName(),
				attachment.getContentType(),
				attachment.getByteSize(),
				attachment.getCreatedAt()
		);
	}

	private static String fileName(String original) {
		String name = original == null ? "file" : original;
		int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
		name = slash >= 0 ? name.substring(slash + 1) : name;
		name = name.replace("\"", "").replace("\r", "").replace("\n", "").trim();
		if (name.isBlank()) {
			name = "file";
		}
		return name.length() > 200 ? name.substring(0, 200) : name;
	}

}
