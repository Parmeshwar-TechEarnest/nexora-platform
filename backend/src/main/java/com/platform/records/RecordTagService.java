package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.domain.DataTable;
import com.platform.domain.RecordTag;
import com.platform.domain.RecordTagLink;
import com.platform.domain.RecordTagLinkRepository;
import com.platform.domain.RecordTagRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class RecordTagService {

	private final CatalogService catalogService;
	private final RecordService recordService;
	private final RecordTagRepository tagRepository;
	private final RecordTagLinkRepository linkRepository;

	public RecordTagService(
			CatalogService catalogService,
			RecordService recordService,
			RecordTagRepository tagRepository,
			RecordTagLinkRepository linkRepository
	) {
		this.catalogService = catalogService;
		this.recordService = recordService;
		this.tagRepository = tagRepository;
		this.linkRepository = linkRepository;
	}

	@Transactional(readOnly = true)
	public RecordTagMapResponse map(PlatformPrincipal principal, UUID tableId) {
		catalogService.requireReadable(principal, tableId);
		List<RecordTag> tags = tagRepository.findByTable_IdOrderByNameAsc(tableId);
		List<RecordTagResponse> tagResponses = tags.stream()
				.map(tag -> new RecordTagResponse(tag.getId(), tag.getName(), linkRepository.countByTagId(tag.getId())))
				.toList();
		Map<UUID, List<RecordTagResponse>> byRecord = new LinkedHashMap<>();
		for (RecordTagLink link : linkRepository.findForTable(tableId)) {
			RecordTag tag = link.getTag();
			byRecord.computeIfAbsent(link.getRecordId(), ignored -> new ArrayList<>())
					.add(new RecordTagResponse(tag.getId(), tag.getName(), 0));
		}
		return new RecordTagMapResponse(tagResponses, byRecord);
	}

	@Transactional(readOnly = true)
	public List<RecordTagResponse> forRecord(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		catalogService.requireReadable(principal, tableId);
		recordService.get(principal, tableId, recordId);
		return linkRepository.findForRecord(tableId, recordId).stream()
				.map(link -> new RecordTagResponse(link.getTag().getId(), link.getTag().getName(), 0))
				.toList();
	}

	@Transactional
	public RecordTagResponse add(PlatformPrincipal principal, UUID tableId, UUID recordId, SaveRecordTagRequest request) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		recordService.get(principal, tableId, recordId);
		String name = normalize(request == null ? null : request.name());
		RecordTag tag = tagRepository.findByTableAndName(tableId, name)
				.orElseGet(() -> createTag(principal, table, name));
		if (linkRepository.findByTagIdAndRecordId(tag.getId(), recordId).isPresent()) {
			return new RecordTagResponse(tag.getId(), tag.getName(), linkRepository.countByTagId(tag.getId()));
		}
		RecordTagLink link = new RecordTagLink();
		link.setTag(tag);
		link.setRecordId(recordId);
		link.setTaggedBy(principal.getUserId());
		link.setTaggedAt(Instant.now());
		linkRepository.save(link);
		return new RecordTagResponse(tag.getId(), tag.getName(), linkRepository.countByTagId(tag.getId()));
	}

	@Transactional
	public void remove(PlatformPrincipal principal, UUID tableId, UUID recordId, UUID tagId) {
		catalogService.requireReadable(principal, tableId);
		recordService.get(principal, tableId, recordId);
		RecordTag tag = tagRepository.findById(tagId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tag not found"));
		if (!tag.getTable().getId().equals(tableId)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Tag not found");
		}
		linkRepository.deleteByTagIdAndRecordId(tagId, recordId);
		if (linkRepository.countByTagId(tagId) == 0) {
			tagRepository.delete(tag);
		}
	}

	private RecordTag createTag(PlatformPrincipal principal, DataTable table, String name) {
		RecordTag tag = new RecordTag();
		tag.setId(UUID.randomUUID());
		tag.setInstanceId(principal.getInstanceId());
		tag.setTable(table);
		tag.setName(name);
		tag.setCreatedBy(principal.getUserId());
		tag.setCreatedAt(Instant.now());
		return tagRepository.save(tag);
	}

	private static String normalize(String raw) {
		String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
		if (name.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tag name is required");
		}
		if (name.length() > 40) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tag name must be 40 characters or fewer");
		}
		if (!name.matches("[\\p{L}\\p{N}][\\p{L}\\p{N} ._\\-]{0,39}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tag name uses letters, numbers, spaces, dots, underscores, or hyphens");
		}
		return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
	}
}
