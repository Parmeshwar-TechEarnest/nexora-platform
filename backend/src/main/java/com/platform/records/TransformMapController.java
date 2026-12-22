package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.TransformMap;
import com.platform.domain.TransformMapRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/import/maps")
public class TransformMapController {

	private final TransformMapRepository maps;

	public TransformMapController(TransformMapRepository maps) {
		this.maps = maps;
	}

	@GetMapping
	public List<TransformMap> list(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		return maps.findByInstanceIdOrderByNameAsc(principal.getInstanceId());
	}

	@PostMapping
	public TransformMap create(
			Authentication authentication,
			@Valid @RequestBody CreateTransformMapRequest request
	) {
		PlatformPrincipal principal = requireAdmin(authentication);
		TransformMap entity = new TransformMap();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setName(request.name().trim());
		entity.setTargetTableId(request.targetTableId());
		entity.setCoalesceField(request.coalesceField() == null ? "" : request.coalesceField().trim());
		entity.setFieldMappingsJson(request.fieldMappingsJson() == null || request.fieldMappingsJson().isBlank() ? "{}" : request.fieldMappingsJson().trim());
		entity.setOnBeforeScript(request.onBeforeScript() == null ? "" : request.onBeforeScript());
		entity.setScheduleCron(request.scheduleCron() == null ? "" : request.scheduleCron().trim());
		entity.setActive(true);
		entity.setCreatedAt(Instant.now());
		return maps.save(entity);
	}

	private PlatformPrincipal requireAdmin(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal
				&& "ADMIN".equalsIgnoreCase(platformPrincipal.getRole())) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
	}

	public record CreateTransformMapRequest(
			@NotBlank String name,
			@NotNull UUID targetTableId,
			String coalesceField,
			String fieldMappingsJson,
			String onBeforeScript,
			String scheduleCron
	) {}
}
