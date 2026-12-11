package com.platform.properties;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/properties")
public class PropertyController {

	private final PropertyService propertyService;

	public PropertyController(PropertyService propertyService) {
		this.propertyService = propertyService;
	}

	@GetMapping
	public List<PropertyResponse> list(Authentication authentication) {
		return propertyService.list(principal(authentication));
	}

	@PutMapping
	public PropertyResponse save(Authentication authentication, @Valid @RequestBody SavePropertyRequest request) {
		return propertyService.save(principal(authentication), request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
