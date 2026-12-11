package com.platform.integration;

import com.platform.domain.OutboundCall;
import com.platform.domain.OutboundCallRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class OutboundCallRecorder {

	private final OutboundCallRepository calls;

	public OutboundCallRecorder(OutboundCallRepository calls) {
		this.calls = calls;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void remember(
			UUID instanceId,
			UUID endpointId,
			String endpointName,
			String address,
			String tableLabel,
			String recordNumber,
			boolean succeeded,
			Integer statusCode,
			String detail
	) {
		OutboundCall call = new OutboundCall();
		call.setId(UUID.randomUUID());
		call.setInstanceId(instanceId);
		call.setEndpointId(endpointId);
		call.setEndpointName(endpointName);
		call.setAddress(address);
		call.setTableLabel(tableLabel == null ? "" : tableLabel);
		call.setRecordNumber(recordNumber == null ? "" : recordNumber);
		call.setSucceeded(succeeded);
		call.setStatusCode(statusCode);
		call.setDetail(detail);
		call.setCalledAt(Instant.now());
		calls.saveAndFlush(call);
	}

}
