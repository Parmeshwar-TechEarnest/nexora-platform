package com.platform.knowledge;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public final class KnowledgeRequests {

	private KnowledgeRequests() {
	}

	public record SaveBaseRequest(
			UUID id,
			@NotBlank String name,
			String detail,
			Boolean active
	) {
	}

	public record SaveCategoriesRequest(
			@NotNull @Valid List<CategorySpec> categories
	) {
		public record CategorySpec(
				UUID id,
				@NotBlank String name,
				String detail,
				Integer position
		) {
		}
	}

	public record SaveArticleRequest(
			UUID id,
			@NotNull UUID knowledgeBaseId,
			UUID categoryId,
			@NotBlank String title,
			String body
	) {
	}

	public record TransitionRequest(
			@NotBlank String state
	) {
	}

	public record SaveAudienceRequest(
			@NotNull @Valid List<AudienceRuleSpec> rules
	) {
		public record AudienceRuleSpec(
				@NotBlank String subjectKind,
				String role,
				UUID groupId
		) {
		}
	}

	public record AttachArticleRequest(
			@NotNull UUID tableId,
			@NotNull UUID recordId,
			@NotNull UUID articleId
	) {
	}

	public record FeedbackRequest(
			@NotNull Boolean helpful
	) {
	}

}
