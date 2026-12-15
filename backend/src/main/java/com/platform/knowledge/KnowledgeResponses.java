package com.platform.knowledge;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class KnowledgeResponses {

	private KnowledgeResponses() {
	}

	public record KnowledgeTreeResponse(List<BaseResponse> bases) {
	}

	public record AudienceRule(
			String subjectKind,
			String role,
			UUID groupId,
			String groupName
	) {
	}

	public record BaseResponse(
			UUID id,
			String name,
			String detail,
			boolean active,
			List<CategoryResponse> categories,
			List<ArticleSummary> articles,
			long articleCount,
			List<AudienceRule> audience
	) {
	}

	public record CategoryResponse(
			UUID id,
			String name,
			String detail,
			int position
	) {
	}

	public record ArticleSummary(
			UUID id,
			String number,
			String title,
			String state,
			int version,
			int viewCount,
			int helpfulCount,
			int notHelpfulCount,
			UUID knowledgeBaseId,
			String knowledgeBaseName,
			UUID categoryId,
			String categoryName,
			Instant updatedAt
	) {
	}

	public record ArticleResponse(
			UUID id,
			String number,
			String title,
			String body,
			String state,
			int version,
			int viewCount,
			int helpfulCount,
			int notHelpfulCount,
			UUID knowledgeBaseId,
			String knowledgeBaseName,
			UUID categoryId,
			String categoryName,
			List<VersionSummary> versions,
			List<AudienceRule> audience,
			Instant createdAt,
			Instant updatedAt
	) {
	}

	public record VersionSummary(
			int version,
			String title,
			Instant createdAt
	) {
	}

	public record PublishedArticle(
			UUID id,
			String number,
			String title,
			String body,
			int version,
			int viewCount,
			int helpfulCount,
			int notHelpfulCount,
			Boolean myFeedback,
			UUID knowledgeBaseId,
			String knowledgeBaseName,
			UUID categoryId,
			String categoryName
	) {
	}

	public record TopArticle(
			UUID id,
			String number,
			String title,
			String state,
			int version,
			int viewCount,
			int helpfulCount,
			int notHelpfulCount,
			UUID knowledgeBaseId,
			String knowledgeBaseName
	) {
	}

	public record SearchHit(
			UUID id,
			String number,
			String title,
			String snippet,
			int version,
			UUID knowledgeBaseId,
			String knowledgeBaseName,
			UUID categoryId,
			String categoryName
	) {
	}

	public record TaskArticleLink(
			UUID id,
			UUID articleId,
			String number,
			String title,
			int version,
			UUID knowledgeBaseId,
			String knowledgeBaseName,
			Instant createdAt
	) {
	}

}
