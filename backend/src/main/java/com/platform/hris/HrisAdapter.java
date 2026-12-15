package com.platform.hris;

import com.platform.records.RecordResponse;

import java.net.http.HttpRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface HrisAdapter {

	String code();

	List<String> authFields();

	Map<String, Object> samplePayload();

	void requireAuth(RecordResponse connector);

	HttpRequest.Builder authorize(HttpRequest.Builder builder, RecordResponse connector);

	List<HrisInboundRequest> samplePeople(UUID connectorId);

	List<HrisInboundRequest> parsePeople(String body);

}
