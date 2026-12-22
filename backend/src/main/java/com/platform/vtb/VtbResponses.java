package com.platform.vtb;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class VtbResponses {

	private VtbResponses() {
	}

	public record BoardResponse(
			UUID id,
			String name,
			UUID tableId,
			String laneField,
			Instant createdAt,
			Instant updatedAt
	) {
	}

	public record BoardCardsResponse(
			BoardResponse board,
			List<LaneResponse> lanes
	) {
	}

	public record LaneResponse(
			String value,
			List<CardResponse> cards
	) {
	}

	public record CardResponse(
			UUID id,
			String number,
			String summary,
			Map<String, String> values
	) {
	}
}
