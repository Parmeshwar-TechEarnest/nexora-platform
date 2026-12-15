package com.platform.properties;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class BrandingService {

	public static final String LOGO_TEXT = "branding.logo.text";
	public static final String PRIMARY_COLOR = "branding.primary.color";
	public static final String LOGIN_BANNER = "branding.login.banner";
	public static final String DEFAULT_HOME = "branding.default.home";

	private static final String FALLBACK_LOGO = "Nexora";
	private static final String FALLBACK_COLOR = "#1d4ed8";
	private static final Set<String> ALLOWED_HOMES = Set.of(
			"",
			"/",
			"/home",
			"/portal",
			"/catalog",
			"/inbox",
			"/admin",
			"/studio"
	);

	private final PropertyService propertyService;
	private final CustomerInstanceRepository instanceRepository;

	public BrandingService(PropertyService propertyService, CustomerInstanceRepository instanceRepository) {
		this.propertyService = propertyService;
		this.instanceRepository = instanceRepository;
	}

	@Transactional
	public BrandingResponse forSlug(String slug) {
		String normalized = slug == null ? "" : slug.trim().toLowerCase(Locale.ROOT);
		if (normalized.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Instance is required");
		}
		CustomerInstance instance = instanceRepository.findBySlug(normalized)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance was not found"));
		ensureDefaults(instance.getId());
		return read(instance.getId());
	}

	@Transactional
	public BrandingResponse forPrincipal(PlatformPrincipal principal) {
		ensureDefaults(principal.getInstanceId());
		return read(principal.getInstanceId());
	}

	@Transactional
	public BrandingResponse save(PlatformPrincipal principal, BrandingResponse request) {
		if (!principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can change branding");
		}
		UUID instanceId = principal.getInstanceId();
		ensureDefaults(instanceId);
		String logo = request.logoText() == null ? FALLBACK_LOGO : request.logoText().trim();
		if (logo.isBlank()) {
			logo = FALLBACK_LOGO;
		}
		if (logo.length() > 40) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Logo text is limited to 40 characters");
		}
		String color = normalizeColor(request.primaryColor());
		String banner = request.loginBanner() == null ? "" : request.loginBanner().trim();
		if (banner.length() > 240) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Login banner is limited to 240 characters");
		}
		String home = normalizeHome(request.defaultHome());
		propertyService.apply(instanceId, LOGO_TEXT, logo, "Logo text on login and the Work header");
		propertyService.apply(instanceId, PRIMARY_COLOR, color, "Primary brand color (hex)");
		propertyService.apply(instanceId, LOGIN_BANNER, banner, "Message shown on the login page");
		propertyService.apply(instanceId, DEFAULT_HOME, home, "Default path after sign-in (/home, /portal, …)");
		return read(instanceId);
	}

	@Transactional
	public void ensureDefaults(UUID instanceId) {
		propertyService.applyIfAbsent(instanceId, LOGO_TEXT, FALLBACK_LOGO, "Logo text on login and the Work header");
		propertyService.applyIfAbsent(instanceId, PRIMARY_COLOR, FALLBACK_COLOR, "Primary brand color (hex)");
		propertyService.applyIfAbsent(instanceId, LOGIN_BANNER, "", "Message shown on the login page");
		propertyService.applyIfAbsent(instanceId, DEFAULT_HOME, "", "Default path after sign-in (/home, /portal, …)");
	}

	private BrandingResponse read(UUID instanceId) {
		return new BrandingResponse(
				propertyService.value(instanceId, LOGO_TEXT, FALLBACK_LOGO),
				normalizeColor(propertyService.value(instanceId, PRIMARY_COLOR, FALLBACK_COLOR)),
				propertyService.value(instanceId, LOGIN_BANNER, ""),
				normalizeHome(propertyService.value(instanceId, DEFAULT_HOME, ""))
		);
	}

	static String normalizeColor(String raw) {
		String value = raw == null ? "" : raw.trim();
		if (value.isBlank()) {
			return FALLBACK_COLOR;
		}
		if (!value.startsWith("#")) {
			value = "#" + value;
		}
		String hex = value.toLowerCase(Locale.ROOT);
		if (!hex.matches("#[0-9a-f]{6}") && !hex.matches("#[0-9a-f]{3}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Primary color must be a hex value such as #1d4ed8");
		}
		if (hex.length() == 4) {
			char r = hex.charAt(1);
			char g = hex.charAt(2);
			char b = hex.charAt(3);
			return "#" + r + r + g + g + b + b;
		}
		return hex;
	}

	static String normalizeHome(String raw) {
		String value = raw == null ? "" : raw.trim();
		if (value.isBlank()) {
			return "";
		}
		if (!value.startsWith("/")) {
			value = "/" + value;
		}
		String path = value.toLowerCase(Locale.ROOT);
		if (!ALLOWED_HOMES.contains(path)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Default home must be one of /home, /portal, /catalog, /inbox, /admin, /studio");
		}
		return "/".equals(path) ? "" : path;
	}
}
