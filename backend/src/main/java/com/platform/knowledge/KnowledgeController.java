package com.platform.knowledge;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

	private final KnowledgeService knowledgeService;

	public KnowledgeController(KnowledgeService knowledgeService) {
		this.knowledgeService = knowledgeService;
	}

	@GetMapping
	public KnowledgeResponses.KnowledgeTreeResponse tree(Authentication authentication) {
		return knowledgeService.tree(principal(authentication));
	}

	@GetMapping("/published")
	public List<KnowledgeResponses.PublishedArticle> published(Authentication authentication) {
		return knowledgeService.published(principal(authentication));
	}

	@GetMapping("/search")
	public List<KnowledgeResponses.SearchHit> search(
			Authentication authentication,
			@RequestParam(defaultValue = "") String q
	) {
		return knowledgeService.search(principal(authentication), q);
	}

	@GetMapping("/top")
	public List<KnowledgeResponses.TopArticle> top(
			Authentication authentication,
			@RequestParam(defaultValue = "views") String sort,
			@RequestParam(required = false) Integer limit
	) {
		return knowledgeService.topArticles(principal(authentication), sort, limit);
	}

	@PostMapping("/articles/{articleId}/view")
	public KnowledgeResponses.PublishedArticle recordView(
			Authentication authentication,
			@PathVariable UUID articleId
	) {
		return knowledgeService.recordView(principal(authentication), articleId);
	}

	@PutMapping("/articles/{articleId}/feedback")
	public KnowledgeResponses.PublishedArticle feedback(
			Authentication authentication,
			@PathVariable UUID articleId,
			@Valid @RequestBody KnowledgeRequests.FeedbackRequest request
	) {
		return knowledgeService.submitFeedback(principal(authentication), articleId, request);
	}

	@GetMapping("/links")
	public List<KnowledgeResponses.TaskArticleLink> listLinks(
			Authentication authentication,
			@RequestParam UUID tableId,
			@RequestParam UUID recordId
	) {
		return knowledgeService.listTaskArticles(principal(authentication), tableId, recordId);
	}

	@PostMapping("/links")
	public KnowledgeResponses.TaskArticleLink attach(
			Authentication authentication,
			@Valid @RequestBody KnowledgeRequests.AttachArticleRequest request
	) {
		return knowledgeService.attachArticle(principal(authentication), request);
	}

	@DeleteMapping("/links/{linkId}")
	public void detach(Authentication authentication, @PathVariable UUID linkId) {
		knowledgeService.detachArticle(principal(authentication), linkId);
	}

	@PutMapping("/bases")
	public KnowledgeResponses.BaseResponse saveBase(
			Authentication authentication,
			@Valid @RequestBody KnowledgeRequests.SaveBaseRequest request
	) {
		return knowledgeService.saveBase(principal(authentication), request);
	}

	@PutMapping("/bases/{baseId}/categories")
	public KnowledgeResponses.BaseResponse saveCategories(
			Authentication authentication,
			@PathVariable UUID baseId,
			@Valid @RequestBody KnowledgeRequests.SaveCategoriesRequest request
	) {
		return knowledgeService.saveCategories(principal(authentication), baseId, request);
	}

	@PutMapping("/bases/{baseId}/audience")
	public KnowledgeResponses.BaseResponse saveBaseAudience(
			Authentication authentication,
			@PathVariable UUID baseId,
			@Valid @RequestBody KnowledgeRequests.SaveAudienceRequest request
	) {
		return knowledgeService.saveBaseAudience(principal(authentication), baseId, request);
	}

	@PutMapping("/articles")
	public KnowledgeResponses.ArticleResponse saveArticle(
			Authentication authentication,
			@Valid @RequestBody KnowledgeRequests.SaveArticleRequest request
	) {
		return knowledgeService.saveArticle(principal(authentication), request);
	}

	@GetMapping("/articles/{articleId}")
	public KnowledgeResponses.ArticleResponse getArticle(
			Authentication authentication,
			@PathVariable UUID articleId
	) {
		return knowledgeService.getArticle(principal(authentication), articleId);
	}

	@PutMapping("/articles/{articleId}/state")
	public KnowledgeResponses.ArticleResponse transition(
			Authentication authentication,
			@PathVariable UUID articleId,
			@Valid @RequestBody KnowledgeRequests.TransitionRequest request
	) {
		return knowledgeService.transition(principal(authentication), articleId, request);
	}

	@PutMapping("/articles/{articleId}/audience")
	public KnowledgeResponses.ArticleResponse saveArticleAudience(
			Authentication authentication,
			@PathVariable UUID articleId,
			@Valid @RequestBody KnowledgeRequests.SaveAudienceRequest request
	) {
		return knowledgeService.saveArticleAudience(principal(authentication), articleId, request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
