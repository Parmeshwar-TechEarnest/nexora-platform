package com.platform.cmdb;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.CmdbRelationship;
import com.platform.domain.CmdbRelationshipRepository;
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
@RequestMapping("/api/cmdb")
public class CmdbController {

	private final CmdbRelationshipRepository relationships;

	public CmdbController(CmdbRelationshipRepository relationships) {
		this.relationships = relationships;
	}

	@GetMapping("/relationships")
	public List<CmdbRelationship> listRelationships(Authentication authentication) {
		PlatformPrincipal principal = principal(authentication);
		return relationships.findByInstanceIdOrderByCreatedAtDesc(principal.getInstanceId());
	}

	@PostMapping("/relationships")
	public CmdbRelationship createRelationship(
			Authentication authentication,
			@Valid @RequestBody CreateRelationshipRequest request
	) {
		PlatformPrincipal principal = principal(authentication);
		CmdbRelationship rel = new CmdbRelationship();
		rel.setId(UUID.randomUUID());
		rel.setInstanceId(principal.getInstanceId());
		rel.setFromTableId(request.fromTableId());
		rel.setFromRecordId(request.fromRecordId());
		rel.setFromLabel(request.fromLabel() == null ? "" : request.fromLabel().trim());
		rel.setRelationshipType(request.relationshipType().trim().toUpperCase());
		rel.setToTableId(request.toTableId());
		rel.setToRecordId(request.toRecordId());
		rel.setToLabel(request.toLabel() == null ? "" : request.toLabel().trim());
		rel.setCreatedAt(Instant.now());
		return relationships.save(rel);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

	public record CreateRelationshipRequest(
			@NotNull UUID fromTableId,
			@NotNull UUID fromRecordId,
			String fromLabel,
			@NotBlank String relationshipType,
			@NotNull UUID toTableId,
			@NotNull UUID toRecordId,
			String toLabel
	) {
	}
}
