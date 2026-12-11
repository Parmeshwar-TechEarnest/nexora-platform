package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/search")
public class SearchController {

	private final SearchService searchService;

	public SearchController(SearchService searchService) {
		this.searchService = searchService;
	}

	@GetMapping
	public List<SearchHitResponse> search(Authentication authentication, @RequestParam(defaultValue = "") String q) {
		return searchService.search((PlatformPrincipal) authentication.getPrincipal(), q);
	}

}
