package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class ImportRowWriter {

	private final RecordService recordService;

	public ImportRowWriter(RecordService recordService) {
		this.recordService = recordService;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public UUID load(PlatformPrincipal principal, UUID tableId, Map<String, String> values) {
		return recordService.create(principal, tableId, new SaveRecordRequest(values)).id();
	}

}
