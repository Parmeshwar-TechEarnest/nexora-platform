package com.platform.vtb;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.domain.DataTable;
import com.platform.domain.VtbBoard;
import com.platform.domain.VtbBoardRepository;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import com.platform.records.SaveRecordRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class VtbService {

	private final VtbBoardRepository boards;
	private final CatalogService catalogService;
	private final RecordService recordService;

	public VtbService(
			VtbBoardRepository boards,
			CatalogService catalogService,
			RecordService recordService
	) {
		this.boards = boards;
		this.catalogService = catalogService;
		this.recordService = recordService;
	}

	@Transactional(readOnly = true)
	public List<VtbResponses.BoardResponse> list(PlatformPrincipal principal) {
		return boards.findByInstanceIdOrderByUpdatedAtDesc(principal.getInstanceId()).stream()
				.map(this::toResponse)
				.toList();
	}

	@Transactional
	public VtbResponses.BoardResponse create(
			PlatformPrincipal principal,
			VtbRequests.CreateBoardRequest request
	) {
		if (!"ADMIN".equalsIgnoreCase(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
		}
		catalogService.requireReadable(principal, request.tableId());
		Instant now = Instant.now();
		VtbBoard board = new VtbBoard();
		board.setId(UUID.randomUUID());
		board.setInstanceId(principal.getInstanceId());
		board.setName(request.name().trim());
		board.setTableId(request.tableId());
		board.setLaneField(request.laneField() == null || request.laneField().isBlank() ? "state" : request.laneField().trim());
		board.setCreatedAt(now);
		board.setUpdatedAt(now);
		boards.save(board);
		return toResponse(board);
	}

	@Transactional(readOnly = true)
	public VtbResponses.BoardCardsResponse cards(PlatformPrincipal principal, UUID boardId) {
		VtbBoard board = requireBoard(principal, boardId);
		DataTable table = catalogService.requireReadable(principal, board.getTableId());
		List<RecordResponse> records = recordService.list(principal, table.getId(), List.of());

		Map<String, List<VtbResponses.CardResponse>> grouped = new LinkedHashMap<>();
		for (RecordResponse row : records) {
			String lane = row.values().getOrDefault(board.getLaneField(), "");
			if (lane == null || lane.isBlank()) {
				lane = "(unassigned)";
			}
			String number = row.values().getOrDefault("number", "");
			String summary = row.values().getOrDefault("short_description",
					row.values().getOrDefault("title", row.values().getOrDefault("name", "")));
			grouped.computeIfAbsent(lane, k -> new ArrayList<>())
					.add(new VtbResponses.CardResponse(row.id(), number, summary, row.values()));
		}

		List<VtbResponses.LaneResponse> lanes = grouped.entrySet().stream()
				.map(e -> new VtbResponses.LaneResponse(e.getKey(), e.getValue()))
				.toList();
		return new VtbResponses.BoardCardsResponse(toResponse(board), lanes);
	}

	@Transactional
	public VtbResponses.BoardCardsResponse moveCard(
			PlatformPrincipal principal,
			UUID boardId,
			UUID recordId,
			VtbRequests.MoveCardRequest request
	) {
		VtbBoard board = requireBoard(principal, boardId);
		recordService.update(principal, board.getTableId(), recordId, new SaveRecordRequest(Map.of(board.getLaneField(), request.laneValue().trim())));
		return cards(principal, boardId);
	}

	private VtbBoard requireBoard(PlatformPrincipal principal, UUID boardId) {
		return boards.findByIdAndInstanceId(boardId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Board not found"));
	}

	private VtbResponses.BoardResponse toResponse(VtbBoard board) {
		return new VtbResponses.BoardResponse(
				board.getId(),
				board.getName(),
				board.getTableId(),
				board.getLaneField(),
				board.getCreatedAt(),
				board.getUpdatedAt()
		);
	}
}
