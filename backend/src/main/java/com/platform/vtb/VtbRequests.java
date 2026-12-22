package com.platform.vtb;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public final class VtbRequests {

	private VtbRequests() {
	}

	public record CreateBoardRequest(
			@NotBlank String name,
			@NotNull UUID tableId,
			String laneField
	) {
	}

	public record MoveCardRequest(
			@NotBlank String laneValue
	) {
	}
}
