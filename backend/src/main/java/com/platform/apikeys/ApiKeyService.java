package com.platform.apikeys;

import com.platform.auth.PlatformPrincipal;
import com.platform.directory.EffectiveRoleService;
import com.platform.domain.ApiKey;
import com.platform.domain.ApiKeyRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ApiKeyService {

	public static final String HEADER = "X-Platform-Api-Key";

	private final ApiKeyRepository apiKeys;
	private final PlatformUserRepository users;
	private final EffectiveRoleService roleService;
	private final SecureRandom random = new SecureRandom();

	public ApiKeyService(ApiKeyRepository apiKeys, PlatformUserRepository users, EffectiveRoleService roleService) {
		this.apiKeys = apiKeys;
		this.users = users;
		this.roleService = roleService;
	}

	@Transactional(readOnly = true)
	public List<ApiKeyResponse> list(PlatformPrincipal principal) {
		requireAdmin(principal);
		return apiKeys.findByInstanceIdOrderByCreatedAtDesc(principal.getInstanceId()).stream()
				.map(key -> toResponse(key, null))
				.toList();
	}

	@Transactional
	public ApiKeyResponse create(PlatformPrincipal principal, CreateApiKeyRequest request) {
		requireAdmin(principal);
		String name = request == null || request.name() == null ? "" : request.name().trim();
		if (name.isEmpty() || name.length() > 120) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a name for the API key");
		}
		if (request.userId() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a person for the API key");
		}
		PlatformUser person = users.findById(request.userId())
				.filter(found -> found.getInstance().getId().equals(principal.getInstanceId()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Person not found"));
		if (!person.isActive()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That person is inactive");
		}
		String raw = newToken();
		ApiKey key = new ApiKey();
		key.setId(UUID.randomUUID());
		key.setInstanceId(principal.getInstanceId());
		key.setUserId(person.getId());
		key.setName(name);
		key.setTokenPrefix(raw.substring(0, Math.min(12, raw.length())));
		key.setTokenHash(hash(raw));
		key.setCreatedBy(principal.getUserId());
		key.setCreatedAt(Instant.now());
		apiKeys.save(key);
		return toResponse(key, raw);
	}

	@Transactional
	public void revoke(PlatformPrincipal principal, UUID keyId) {
		requireAdmin(principal);
		ApiKey key = apiKeys.findByIdAndInstanceId(keyId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "API key not found"));
		if (key.getRevokedAt() != null) {
			return;
		}
		key.setRevokedAt(Instant.now());
	}

	@Transactional
	public Optional<PlatformPrincipal> authenticate(String rawToken) {
		if (rawToken == null || rawToken.isBlank()) {
			return Optional.empty();
		}
		String trimmed = rawToken.trim();
		ApiKey key = apiKeys.findByTokenHashAndRevokedAtIsNull(hash(trimmed)).orElse(null);
		if (key == null) {
			return Optional.empty();
		}
		PlatformUser person = users.findById(key.getUserId()).orElse(null);
		if (person == null || !person.isActive() || !person.getInstance().getId().equals(key.getInstanceId())) {
			return Optional.empty();
		}
		key.setLastUsedAt(Instant.now());
		return Optional.of(new PlatformPrincipal(person, roleService.codes(person)));
	}

	private ApiKeyResponse toResponse(ApiKey key, String rawToken) {
		PlatformUser person = users.findById(key.getUserId()).orElse(null);
		return new ApiKeyResponse(
				key.getId(),
				key.getName(),
				key.getUserId(),
				person == null ? "" : person.getUsername(),
				person == null ? "" : person.getDisplayName(),
				key.getTokenPrefix(),
				rawToken,
				key.getCreatedAt(),
				key.getLastUsedAt(),
				key.getRevokedAt()
		);
	}

	private static void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can manage API keys");
		}
	}

	private String newToken() {
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		return "pk_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	static String hash(String raw) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hashed = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hashed);
		} catch (Exception exception) {
			throw new IllegalStateException("Unable to hash API key", exception);
		}
	}

}
