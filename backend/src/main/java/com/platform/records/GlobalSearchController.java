package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.catalog.TableSummaryResponse;
import com.platform.domain.KnowledgeArticle;
import com.platform.domain.KnowledgeArticleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/global-search")
public class GlobalSearchController {

	private final CatalogService catalogService;
	private final RecordService recordService;
	private final KnowledgeArticleRepository articles;

	public GlobalSearchController(
			CatalogService catalogService,
			RecordService recordService,
			KnowledgeArticleRepository articles
	) {
		this.catalogService = catalogService;
		this.recordService = recordService;
		this.articles = articles;
	}

	@GetMapping
	public List<SearchResult> search(
			Authentication authentication,
			@RequestParam(defaultValue = "") String q
	) {
		PlatformPrincipal principal = principal(authentication);
		String needle = q.trim().toLowerCase(Locale.ROOT);
		if (needle.isEmpty()) {
			return List.of();
		}
		List<SearchResult> hits = new ArrayList<>();

		for (TableSummaryResponse table : catalogService.listTables(principal)) {
			if (table.label().toLowerCase(Locale.ROOT).contains(needle)) {
				hits.add(new SearchResult("Table", table.label(), "Table", "/tables/" + table.id()));
			}
			for (RecordResponse rec : recordService.list(principal, table.id(), List.of())) {
				String joined = String.join(" ", rec.values().values()).toLowerCase(Locale.ROOT);
				if (joined.contains(needle)) {
					String title = rec.values().getOrDefault("number",
							rec.values().getOrDefault("name", rec.values().getOrDefault("short_description", rec.id().toString())));
					hits.add(new SearchResult("Record (" + table.label() + ")", title,
							rec.values().getOrDefault("short_description", ""), "/tables/" + table.id()));
					if (hits.size() >= 30) break;
				}
			}
			if (hits.size() >= 30) break;
		}

		for (KnowledgeArticle article : articles.findByInstanceIdOrderByUpdatedAtDesc(principal.getInstanceId())) {
			if (article.getTitle().toLowerCase(Locale.ROOT).contains(needle)
					|| article.getBody().toLowerCase(Locale.ROOT).contains(needle)) {
				hits.add(new SearchResult("Knowledge", article.getTitle(), article.getNumber(), "/knowledge-studio"));
			}
		}
		return hits;
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

	public record SearchResult(String source, String title, String subtitle, String path) {}
}
