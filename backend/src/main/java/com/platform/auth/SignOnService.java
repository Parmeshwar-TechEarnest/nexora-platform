package com.platform.auth;

import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SignOnService {

	private static final long PROOF_WINDOW_SECONDS = 300;

	private final CustomerInstanceRepository instanceRepository;
	private final PlatformUserRepository userRepository;
	private final ConcurrentHashMap<String, Long> usedProofs = new ConcurrentHashMap<>();

	public SignOnService(CustomerInstanceRepository instanceRepository, PlatformUserRepository userRepository) {
		this.instanceRepository = instanceRepository;
		this.userRepository = userRepository;
	}

	@Transactional(readOnly = true)
	public SignOnResponse lookup(String slug) {
		String key = slug == null ? "" : slug.trim();
		if (key.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found");
		}
		CustomerInstance instance = instanceRepository.findBySlug(key)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		String address = instance.isSsoEnabled() ? instance.getIdentityProviderAddress() : null;
		return new SignOnResponse(instance.isSsoEnabled(), address, null);
	}

	@Transactional(readOnly = true)
	public PlatformUser verify(SignOnReturnRequest request) {
		String slug = request == null || request.instance() == null ? "" : request.instance().trim();
		CustomerInstance instance = instanceRepository.findBySlug(slug)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		if (!instance.isSsoEnabled()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Single sign-on is turned off");
		}
		String username = request.username() == null ? "" : request.username().trim();
		Long expires = request.expires();
		long now = Instant.now().getEpochSecond();
		if (username.isEmpty() || expires == null || expires > now + PROOF_WINDOW_SECONDS || !SignOnProofs.matches(instance.getIdentityProviderSecret(), slug, username, expires, request.proof())) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The sign-in proof was not accepted");
		}
		if (expires < now) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "This sign-in proof has expired");
		}
		remember(instance, request.proof(), expires);
		PlatformUser person = userRepository.findByInstanceIdAndUsername(instance.getId(), username)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The sign-in proof was not accepted"));
		if (!person.isActive()) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is inactive");
		}
		return person;
	}

	@Transactional(readOnly = true)
	public SignOnResponse view(PlatformPrincipal principal) {
		CustomerInstance instance = requireAdmin(principal);
		String address = instance.isSsoEnabled() ? instance.getIdentityProviderAddress() : null;
		String secret = instance.isSsoEnabled() ? instance.getIdentityProviderSecret() : null;
		return new SignOnResponse(instance.isSsoEnabled(), address, secret);
	}

	@Transactional
	public SignOnResponse save(PlatformPrincipal principal, SaveSignOnRequest request) {
		CustomerInstance instance = requireAdmin(principal);
		if (!instance.isSsoEnabled()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Single sign-on is turned off");
		}
		String address = request == null || request.address() == null ? "" : request.address().trim();
		if (address.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the identity provider address");
		}
		if (address.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The identity provider address must be 200 characters or fewer");
		}
		instance.setIdentityProviderAddress(address);
		return new SignOnResponse(true, address, instance.getIdentityProviderSecret());
	}

	private void remember(CustomerInstance instance, String proof, long expires) {
		long now = Instant.now().getEpochSecond();
		usedProofs.entrySet().removeIf(entry -> entry.getValue() < now);
		Long previous = usedProofs.putIfAbsent(instance.getId() + ":" + proof, expires);
		if (previous != null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "This sign-in proof was already used");
		}
	}

	private CustomerInstance requireAdmin(PlatformPrincipal principal) {
		if (!principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can change sign-on");
		}
		return instanceRepository.findById(principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
	}

}
