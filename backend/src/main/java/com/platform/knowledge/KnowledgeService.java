package com.platform.knowledge;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.AccessService;
import com.platform.catalog.CatalogService;
import com.platform.catalog.PhysicalTableStore;
import com.platform.domain.AccessOperation;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.KnowledgeArticle;
import com.platform.domain.KnowledgeArticleFeedback;
import com.platform.domain.KnowledgeArticleFeedbackRepository;
import com.platform.domain.KnowledgeArticleRepository;
import com.platform.domain.KnowledgeArticleVersion;
import com.platform.domain.KnowledgeArticleVersionRepository;
import com.platform.domain.KnowledgeAudience;
import com.platform.domain.KnowledgeAudienceRepository;
import com.platform.domain.KnowledgeBase;
import com.platform.domain.KnowledgeBaseRepository;
import com.platform.domain.KnowledgeCategory;
import com.platform.domain.KnowledgeCategoryRepository;
import com.platform.domain.KnowledgeTaskArticle;
import com.platform.domain.KnowledgeTaskArticleRepository;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class KnowledgeService {

	private static final String DRAFT = "DRAFT";
	private static final String REVIEW = "REVIEW";
	private static final String PUBLISHED = "PUBLISHED";
	private static final String RETIRED = "RETIRED";
	private static final String TARGET_BASE = "BASE";
	private static final String TARGET_ARTICLE = "ARTICLE";

	private final KnowledgeBaseRepository baseRepository;
	private final KnowledgeCategoryRepository categoryRepository;
	private final KnowledgeArticleRepository articleRepository;
	private final KnowledgeArticleVersionRepository versionRepository;
	private final KnowledgeAudienceRepository audienceRepository;
	private final KnowledgeTaskArticleRepository taskArticleRepository;
	private final KnowledgeArticleFeedbackRepository feedbackRepository;
	private final PlatformGroupRepository groupRepository;
	private final CatalogService catalogService;
	private final PhysicalTableStore physicalTableStore;
	private final AccessService accessService;

	public KnowledgeService(
			KnowledgeBaseRepository baseRepository,
			KnowledgeCategoryRepository categoryRepository,
			KnowledgeArticleRepository articleRepository,
			KnowledgeArticleVersionRepository versionRepository,
			KnowledgeAudienceRepository audienceRepository,
			KnowledgeTaskArticleRepository taskArticleRepository,
			KnowledgeArticleFeedbackRepository feedbackRepository,
			PlatformGroupRepository groupRepository,
			CatalogService catalogService,
			PhysicalTableStore physicalTableStore,
			AccessService accessService
	) {
		this.baseRepository = baseRepository;
		this.categoryRepository = categoryRepository;
		this.articleRepository = articleRepository;
		this.versionRepository = versionRepository;
		this.audienceRepository = audienceRepository;
		this.taskArticleRepository = taskArticleRepository;
		this.feedbackRepository = feedbackRepository;
		this.groupRepository = groupRepository;
		this.catalogService = catalogService;
		this.physicalTableStore = physicalTableStore;
		this.accessService = accessService;
	}

	@Transactional
	public KnowledgeResponses.KnowledgeTreeResponse tree(PlatformPrincipal principal) {
		ensureStarterBases(principal);
		List<KnowledgeResponses.BaseResponse> bases = new ArrayList<>();
		for (KnowledgeBase base : baseRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId())) {
			bases.add(toBase(base));
		}
		return new KnowledgeResponses.KnowledgeTreeResponse(bases);
	}

	@Transactional(readOnly = true)
	public List<KnowledgeResponses.PublishedArticle> published(PlatformPrincipal principal) {
		List<KnowledgeResponses.PublishedArticle> rows = new ArrayList<>();
		for (VisibleArticle visible : visiblePublished(principal)) {
			rows.add(toPublished(visible, principal));
		}
		return rows;
	}

	@Transactional
	public KnowledgeResponses.PublishedArticle recordView(PlatformPrincipal principal, UUID articleId) {
		VisibleArticle visible = requireVisiblePublished(principal, articleId);
		KnowledgeArticle article = visible.article();
		article.setViewCount(article.getViewCount() + 1);
		articleRepository.save(article);
		return toPublished(visible, principal);
	}

	@Transactional
	public KnowledgeResponses.PublishedArticle submitFeedback(
			PlatformPrincipal principal,
			UUID articleId,
			KnowledgeRequests.FeedbackRequest request
	) {
		VisibleArticle visible = requireVisiblePublished(principal, articleId);
		KnowledgeArticle article = visible.article();
		boolean helpful = Boolean.TRUE.equals(request.helpful());
		Instant now = Instant.now();
		KnowledgeArticleFeedback existing = feedbackRepository.findByArticleIdAndUserId(articleId, principal.getUserId())
				.orElse(null);
		if (existing == null) {
			KnowledgeArticleFeedback row = new KnowledgeArticleFeedback();
			row.setId(UUID.randomUUID());
			row.setInstanceId(principal.getInstanceId());
			row.setArticleId(articleId);
			row.setUserId(principal.getUserId());
			row.setHelpful(helpful);
			row.setCreatedAt(now);
			row.setUpdatedAt(now);
			feedbackRepository.save(row);
			if (helpful) {
				article.setHelpfulCount(article.getHelpfulCount() + 1);
			} else {
				article.setNotHelpfulCount(article.getNotHelpfulCount() + 1);
			}
		} else if (existing.isHelpful() != helpful) {
			if (existing.isHelpful()) {
				article.setHelpfulCount(Math.max(0, article.getHelpfulCount() - 1));
				article.setNotHelpfulCount(article.getNotHelpfulCount() + 1);
			} else {
				article.setNotHelpfulCount(Math.max(0, article.getNotHelpfulCount() - 1));
				article.setHelpfulCount(article.getHelpfulCount() + 1);
			}
			existing.setHelpful(helpful);
			existing.setUpdatedAt(now);
			feedbackRepository.save(existing);
		}
		articleRepository.save(article);
		return toPublished(new VisibleArticle(article, visible.base(), visible.categoryName()), principal);
	}

	@Transactional(readOnly = true)
	public List<KnowledgeResponses.TopArticle> topArticles(PlatformPrincipal principal, String sort, Integer limit) {
		requireAdmin(principal);
		String order = sort == null ? "views" : sort.trim().toLowerCase(Locale.ROOT);
		int max = limit == null ? 10 : Math.min(50, Math.max(1, limit));
		List<KnowledgeArticle> articles = new ArrayList<>(articleRepository.findByInstanceIdOrderByUpdatedAtDesc(principal.getInstanceId()));
		articles.sort((left, right) -> {
			int compare = switch (order) {
				case "helpful" -> Integer.compare(right.getHelpfulCount(), left.getHelpfulCount());
				default -> Integer.compare(right.getViewCount(), left.getViewCount());
			};
			if (compare != 0) {
				return compare;
			}
			return left.getTitle().compareToIgnoreCase(right.getTitle());
		});
		List<KnowledgeResponses.TopArticle> rows = new ArrayList<>();
		for (KnowledgeArticle article : articles) {
			if (rows.size() >= max) {
				break;
			}
			KnowledgeBase base = baseRepository.findById(article.getKnowledgeBaseId()).orElse(null);
			rows.add(new KnowledgeResponses.TopArticle(
					article.getId(),
					article.getNumber(),
					article.getTitle(),
					article.getState() == null ? DRAFT : article.getState(),
					article.getVersion(),
					article.getViewCount(),
					article.getHelpfulCount(),
					article.getNotHelpfulCount(),
					base == null ? null : base.getId(),
					base == null ? null : base.getName()
			));
		}
		return rows;
	}

	@Transactional(readOnly = true)
	public List<KnowledgeResponses.SearchHit> search(PlatformPrincipal principal, String query) {
		String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		if (needle.isEmpty()) {
			return List.of();
		}
		List<KnowledgeResponses.SearchHit> hits = new ArrayList<>();
		for (VisibleArticle visible : visiblePublished(principal)) {
			KnowledgeArticle article = visible.article();
			String title = article.getTitle() == null ? "" : article.getTitle();
			String body = article.getBody() == null ? "" : article.getBody();
			String number = article.getNumber() == null ? "" : article.getNumber();
			if (!title.toLowerCase(Locale.ROOT).contains(needle)
					&& !body.toLowerCase(Locale.ROOT).contains(needle)
					&& !number.toLowerCase(Locale.ROOT).contains(needle)) {
				continue;
			}
			String snippet = title;
			int at = body.toLowerCase(Locale.ROOT).indexOf(needle);
			if (at >= 0) {
				int start = Math.max(0, at - 40);
				int end = Math.min(body.length(), at + needle.length() + 60);
				snippet = body.substring(start, end).trim();
				if (start > 0) {
					snippet = "…" + snippet;
				}
				if (end < body.length()) {
					snippet = snippet + "…";
				}
			}
			hits.add(new KnowledgeResponses.SearchHit(
					article.getId(),
					article.getNumber(),
					article.getTitle(),
					snippet,
					article.getVersion(),
					visible.base().getId(),
					visible.base().getName(),
					article.getCategoryId(),
					visible.categoryName()
			));
			if (hits.size() >= 25) {
				break;
			}
		}
		return hits;
	}

	@Transactional(readOnly = true)
	public List<KnowledgeResponses.TaskArticleLink> listTaskArticles(
			PlatformPrincipal principal,
			UUID tableId,
			UUID recordId
	) {
		requireTaskRecord(principal, tableId, recordId, AccessOperation.READ);
		List<KnowledgeResponses.TaskArticleLink> rows = new ArrayList<>();
		for (KnowledgeTaskArticle link : taskArticleRepository.findByTableIdAndRecordIdOrderByCreatedAtAsc(tableId, recordId)) {
			KnowledgeArticle article = articleRepository.findByIdAndInstanceId(link.getArticleId(), principal.getInstanceId())
					.orElse(null);
			if (article == null) {
				continue;
			}
			KnowledgeBase base = baseRepository.findById(article.getKnowledgeBaseId()).orElse(null);
			rows.add(new KnowledgeResponses.TaskArticleLink(
					link.getId(),
					article.getId(),
					article.getNumber(),
					article.getTitle(),
					article.getVersion(),
					base == null ? null : base.getId(),
					base == null ? null : base.getName(),
					link.getCreatedAt()
			));
		}
		return rows;
	}

	@Transactional
	public KnowledgeResponses.TaskArticleLink attachArticle(
			PlatformPrincipal principal,
			KnowledgeRequests.AttachArticleRequest request
	) {
		requireTaskRecord(principal, request.tableId(), request.recordId(), AccessOperation.WRITE);
		KnowledgeArticle article = articleRepository.findByIdAndInstanceId(request.articleId(), principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found"));
		if (!PUBLISHED.equals(article.getState())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only published articles can be attached");
		}
		Set<UUID> groupIds = new HashSet<>(groupRepository.findIdsForMember(principal.getUserId(), principal.getInstanceId()));
		if (!audienceAllows(TARGET_BASE, article.getKnowledgeBaseId(), principal, groupIds)
				|| !audienceAllows(TARGET_ARTICLE, article.getId(), principal, groupIds)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found");
		}
		if (taskArticleRepository.existsByTableIdAndRecordIdAndArticleId(request.tableId(), request.recordId(), article.getId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Article is already attached to this record");
		}
		KnowledgeTaskArticle link = new KnowledgeTaskArticle();
		link.setId(UUID.randomUUID());
		link.setInstanceId(principal.getInstanceId());
		link.setTableId(request.tableId());
		link.setRecordId(request.recordId());
		link.setArticleId(article.getId());
		link.setCreatedAt(Instant.now());
		link.setCreatedBy(principal.getUserId());
		taskArticleRepository.save(link);
		KnowledgeBase base = baseRepository.findById(article.getKnowledgeBaseId()).orElse(null);
		return new KnowledgeResponses.TaskArticleLink(
				link.getId(),
				article.getId(),
				article.getNumber(),
				article.getTitle(),
				article.getVersion(),
				base == null ? null : base.getId(),
				base == null ? null : base.getName(),
				link.getCreatedAt()
		);
	}

	@Transactional
	public void detachArticle(PlatformPrincipal principal, UUID linkId) {
		KnowledgeTaskArticle link = taskArticleRepository.findByIdAndInstanceId(linkId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Related article not found"));
		requireTaskRecord(principal, link.getTableId(), link.getRecordId(), AccessOperation.WRITE);
		taskArticleRepository.delete(link);
	}

	@Transactional
	public KnowledgeResponses.BaseResponse saveBase(PlatformPrincipal principal, KnowledgeRequests.SaveBaseRequest request) {
		requireAdmin(principal);
		String name = request.name().trim();
		if (name.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keep the knowledge base name under 200 characters");
		}
		KnowledgeBase base;
		if (request.id() != null) {
			base = requireBase(principal, request.id());
			baseRepository.findByInstanceIdAndNameIgnoreCase(principal.getInstanceId(), name)
					.filter(other -> !other.getId().equals(base.getId()))
					.ifPresent(other -> {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A knowledge base named " + name + " already exists");
					});
		} else {
			baseRepository.findByInstanceIdAndNameIgnoreCase(principal.getInstanceId(), name)
					.ifPresent(other -> {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A knowledge base named " + name + " already exists");
					});
			base = new KnowledgeBase();
			base.setId(UUID.randomUUID());
			base.setInstanceId(principal.getInstanceId());
			base.setCreatedAt(Instant.now());
		}
		base.setName(name);
		base.setDetail(request.detail() == null ? "" : request.detail().trim());
		base.setActive(request.active() == null || Boolean.TRUE.equals(request.active()));
		baseRepository.save(base);
		return toBase(base);
	}

	@Transactional
	public KnowledgeResponses.BaseResponse saveCategories(
			PlatformPrincipal principal,
			UUID baseId,
			KnowledgeRequests.SaveCategoriesRequest request
	) {
		requireAdmin(principal);
		KnowledgeBase base = requireBase(principal, baseId);
		List<KnowledgeRequests.SaveCategoriesRequest.CategorySpec> specs =
				request.categories() == null ? List.of() : request.categories();
		Map<UUID, KnowledgeCategory> existing = new LinkedHashMap<>();
		for (KnowledgeCategory category : categoryRepository.findByKnowledgeBaseIdOrderByPositionAscNameAsc(base.getId())) {
			existing.put(category.getId(), category);
		}
		Set<UUID> keep = new HashSet<>();
		Set<String> names = new HashSet<>();
		int position = 1;
		for (KnowledgeRequests.SaveCategoriesRequest.CategorySpec spec : specs) {
			String name = spec.name() == null ? "" : spec.name().trim();
			if (name.isEmpty() || name.length() > 200) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a category name");
			}
			if (!names.add(name.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category names must be unique in a knowledge base");
			}
			KnowledgeCategory category;
			if (spec.id() != null) {
				category = existing.get(spec.id());
				if (category == null) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown category");
				}
			} else {
				category = new KnowledgeCategory();
				category.setId(UUID.randomUUID());
				category.setInstanceId(principal.getInstanceId());
				category.setKnowledgeBaseId(base.getId());
				category.setCreatedAt(Instant.now());
			}
			category.setName(name);
			category.setDetail(spec.detail() == null ? "" : spec.detail().trim());
			category.setPosition(spec.position() == null ? position : Math.max(1, spec.position()));
			categoryRepository.save(category);
			keep.add(category.getId());
			position++;
		}
		for (KnowledgeCategory category : existing.values()) {
			if (keep.contains(category.getId())) {
				continue;
			}
			for (KnowledgeArticle article : articleRepository.findByKnowledgeBaseIdOrderByTitleAsc(base.getId())) {
				if (category.getId().equals(article.getCategoryId())) {
					article.setCategoryId(null);
					article.setUpdatedAt(Instant.now());
					articleRepository.save(article);
				}
			}
			categoryRepository.delete(category);
		}
		return toBase(base);
	}

	@Transactional
	public KnowledgeResponses.BaseResponse saveBaseAudience(
			PlatformPrincipal principal,
			UUID baseId,
			KnowledgeRequests.SaveAudienceRequest request
	) {
		requireAdmin(principal);
		KnowledgeBase base = requireBase(principal, baseId);
		replaceAudience(principal, TARGET_BASE, base.getId(), request);
		return toBase(base);
	}

	@Transactional
	public KnowledgeResponses.ArticleResponse saveArticleAudience(
			PlatformPrincipal principal,
			UUID articleId,
			KnowledgeRequests.SaveAudienceRequest request
	) {
		requireAdmin(principal);
		KnowledgeArticle article = articleRepository.findByIdAndInstanceId(articleId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found"));
		replaceAudience(principal, TARGET_ARTICLE, article.getId(), request);
		return toArticle(article);
	}

	@Transactional
	public KnowledgeResponses.ArticleResponse saveArticle(
			PlatformPrincipal principal,
			KnowledgeRequests.SaveArticleRequest request
	) {
		requireAdmin(principal);
		KnowledgeBase base = requireBase(principal, request.knowledgeBaseId());
		UUID categoryId = request.categoryId();
		if (categoryId != null) {
			KnowledgeCategory category = categoryRepository.findByIdAndInstanceId(categoryId, principal.getInstanceId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a category in this knowledge base"));
			if (!category.getKnowledgeBaseId().equals(base.getId())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a category in this knowledge base");
			}
		}
		String title = request.title().trim();
		if (title.isEmpty() || title.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter an article title");
		}
		Instant now = Instant.now();
		KnowledgeArticle article;
		if (request.id() != null) {
			article = articleRepository.findByIdAndInstanceId(request.id(), principal.getInstanceId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found"));
			if (RETIRED.equals(article.getState())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Move a retired article back to draft before editing");
			}
			if (PUBLISHED.equals(article.getState())) {
				article.setState(DRAFT);
			}
		} else {
			article = new KnowledgeArticle();
			article.setId(UUID.randomUUID());
			article.setInstanceId(principal.getInstanceId());
			article.setNumber(nextNumber(principal.getInstanceId()));
			article.setState(DRAFT);
			article.setVersion(0);
			article.setViewCount(0);
			article.setHelpfulCount(0);
			article.setNotHelpfulCount(0);
			article.setCreatedAt(now);
		}
		article.setKnowledgeBaseId(base.getId());
		article.setCategoryId(categoryId);
		article.setTitle(title);
		article.setBody(request.body() == null ? "" : request.body().trim());
		article.setUpdatedAt(now);
		articleRepository.save(article);
		return toArticle(article);
	}

	@Transactional
	public KnowledgeResponses.ArticleResponse transition(
			PlatformPrincipal principal,
			UUID articleId,
			KnowledgeRequests.TransitionRequest request
	) {
		requireAdmin(principal);
		KnowledgeArticle article = articleRepository.findByIdAndInstanceId(articleId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found"));
		String next = request.state() == null ? "" : request.state().trim().toUpperCase(Locale.ROOT);
		String current = article.getState() == null ? DRAFT : article.getState();
		if (!allowedTransition(current, next)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot move from " + current + " to " + next);
		}
		if (PUBLISHED.equals(next)) {
			int version = article.getVersion() + 1;
			article.setVersion(version);
			KnowledgeArticleVersion snapshot = new KnowledgeArticleVersion();
			snapshot.setId(UUID.randomUUID());
			snapshot.setInstanceId(principal.getInstanceId());
			snapshot.setArticleId(article.getId());
			snapshot.setVersion(version);
			snapshot.setTitle(article.getTitle());
			snapshot.setBody(article.getBody());
			snapshot.setCreatedAt(Instant.now());
			versionRepository.save(snapshot);
		}
		article.setState(next);
		article.setUpdatedAt(Instant.now());
		articleRepository.save(article);
		return toArticle(article);
	}

	@Transactional(readOnly = true)
	public KnowledgeResponses.ArticleResponse getArticle(PlatformPrincipal principal, UUID articleId) {
		KnowledgeArticle article = articleRepository.findByIdAndInstanceId(articleId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found"));
		if (!isAdmin(principal)) {
			if (!PUBLISHED.equals(article.getState())) {
				throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found");
			}
			Set<UUID> groupIds = new HashSet<>(groupRepository.findIdsForMember(principal.getUserId(), principal.getInstanceId()));
			if (!audienceAllows(TARGET_BASE, article.getKnowledgeBaseId(), principal, groupIds)
					|| !audienceAllows(TARGET_ARTICLE, article.getId(), principal, groupIds)) {
				throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found");
			}
		}
		return toArticle(article);
	}

	private void replaceAudience(
			PlatformPrincipal principal,
			String targetKind,
			UUID targetId,
			KnowledgeRequests.SaveAudienceRequest request
	) {
		List<KnowledgeRequests.SaveAudienceRequest.AudienceRuleSpec> specs =
				request.rules() == null ? List.of() : request.rules();
		audienceRepository.deleteByTargetKindAndTargetId(targetKind, targetId);
		audienceRepository.flush();
		Instant now = Instant.now();
		for (KnowledgeRequests.SaveAudienceRequest.AudienceRuleSpec spec : specs) {
			String kind = spec.subjectKind() == null ? "" : spec.subjectKind().trim().toUpperCase(Locale.ROOT);
			KnowledgeAudience row = new KnowledgeAudience();
			row.setId(UUID.randomUUID());
			row.setInstanceId(principal.getInstanceId());
			row.setTargetKind(targetKind);
			row.setTargetId(targetId);
			row.setSubjectKind(kind);
			row.setCreatedAt(now);
			if ("ROLE".equals(kind)) {
				String role = spec.role() == null ? "" : spec.role().trim().toUpperCase(Locale.ROOT);
				if (role.isEmpty() || role.length() > 50) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a role for audience");
				}
				row.setRoleName(role);
				row.setGroupId(null);
			} else if ("GROUP".equals(kind)) {
				if (spec.groupId() == null || !groupRepository.existsByIdAndInstanceId(spec.groupId(), principal.getInstanceId())) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a group for audience");
				}
				row.setRoleName(null);
				row.setGroupId(spec.groupId());
			} else {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Audience is by role or group");
			}
			audienceRepository.save(row);
		}
	}

	private List<VisibleArticle> visiblePublished(PlatformPrincipal principal) {
		Set<UUID> groupIds = new HashSet<>(groupRepository.findIdsForMember(principal.getUserId(), principal.getInstanceId()));
		List<VisibleArticle> rows = new ArrayList<>();
		Map<UUID, KnowledgeBase> bases = new LinkedHashMap<>();
		for (KnowledgeBase base : baseRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId())) {
			if (base.isActive() && audienceAllows(TARGET_BASE, base.getId(), principal, groupIds)) {
				bases.put(base.getId(), base);
			}
		}
		Map<UUID, KnowledgeCategory> categories = new LinkedHashMap<>();
		for (KnowledgeBase base : bases.values()) {
			for (KnowledgeCategory category : categoryRepository.findByKnowledgeBaseIdOrderByPositionAscNameAsc(base.getId())) {
				categories.put(category.getId(), category);
			}
		}
		for (KnowledgeArticle article : articleRepository.findByInstanceIdAndStateOrderByTitleAsc(principal.getInstanceId(), PUBLISHED)) {
			KnowledgeBase base = bases.get(article.getKnowledgeBaseId());
			if (base == null) {
				continue;
			}
			if (!audienceAllows(TARGET_ARTICLE, article.getId(), principal, groupIds)) {
				continue;
			}
			KnowledgeCategory category = article.getCategoryId() == null ? null : categories.get(article.getCategoryId());
			rows.add(new VisibleArticle(article, base, category == null ? null : category.getName()));
		}
		return rows;
	}

	private void requireTaskRecord(PlatformPrincipal principal, UUID tableId, UUID recordId, AccessOperation operation) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		if (!table.isExtendsTask()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Knowledge links are only available on task tables");
		}
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		var record = physicalTableStore.require(table.getStorageName(), principal.getInstanceId(), recordId, fields);
		if (!accessService.canRow(principal, table, operation, record.values())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		if (operation == AccessOperation.WRITE && !accessService.can(principal, table, AccessOperation.WRITE)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot update this record");
		}
	}

	private boolean audienceAllows(String targetKind, UUID targetId, PlatformPrincipal principal, Set<UUID> groupIds) {
		List<KnowledgeAudience> rules = audienceRepository.findByTargetKindAndTargetIdOrderByCreatedAtAsc(targetKind, targetId);
		if (rules.isEmpty()) {
			return true;
		}
		if (isAdmin(principal)) {
			return true;
		}
		for (KnowledgeAudience rule : rules) {
			if ("ROLE".equals(rule.getSubjectKind())
					&& rule.getRoleName() != null
					&& principal.getRoles() != null
					&& principal.getRoles().contains(rule.getRoleName())) {
				return true;
			}
			if ("GROUP".equals(rule.getSubjectKind())
					&& rule.getGroupId() != null
					&& groupIds.contains(rule.getGroupId())) {
				return true;
			}
		}
		return false;
	}

	private boolean allowedTransition(String current, String next) {
		return switch (current) {
			case DRAFT -> REVIEW.equals(next);
			case REVIEW -> DRAFT.equals(next) || PUBLISHED.equals(next);
			case PUBLISHED -> DRAFT.equals(next) || RETIRED.equals(next);
			case RETIRED -> DRAFT.equals(next);
			default -> false;
		};
	}

	private void ensureStarterBases(PlatformPrincipal principal) {
		if (baseRepository.countByInstanceId(principal.getInstanceId()) > 0) {
			return;
		}
		createStarter(principal, "IT Knowledge", "Hardware, software, and IT how-to articles", List.of("Hardware", "Software", "Access"));
		createStarter(principal, "HR Knowledge", "Benefits, payroll, and workplace guidance", List.of("Benefits", "Payroll", "Workplace"));
	}

	private void createStarter(PlatformPrincipal principal, String name, String detail, List<String> categoryNames) {
		KnowledgeBase base = new KnowledgeBase();
		base.setId(UUID.randomUUID());
		base.setInstanceId(principal.getInstanceId());
		base.setName(name);
		base.setDetail(detail);
		base.setActive(true);
		base.setCreatedAt(Instant.now());
		baseRepository.save(base);
		int position = 1;
		for (String categoryName : categoryNames) {
			KnowledgeCategory category = new KnowledgeCategory();
			category.setId(UUID.randomUUID());
			category.setInstanceId(principal.getInstanceId());
			category.setKnowledgeBaseId(base.getId());
			category.setName(categoryName);
			category.setDetail("");
			category.setPosition(position++);
			category.setCreatedAt(Instant.now());
			categoryRepository.save(category);
		}
	}

	private KnowledgeResponses.BaseResponse toBase(KnowledgeBase base) {
		List<KnowledgeResponses.CategoryResponse> categories = categoryRepository
				.findByKnowledgeBaseIdOrderByPositionAscNameAsc(base.getId())
				.stream()
				.map(category -> new KnowledgeResponses.CategoryResponse(
						category.getId(),
						category.getName(),
						category.getDetail(),
						category.getPosition()
				))
				.toList();
		Map<UUID, String> categoryNames = new LinkedHashMap<>();
		for (KnowledgeResponses.CategoryResponse category : categories) {
			categoryNames.put(category.id(), category.name());
		}
		List<KnowledgeResponses.ArticleSummary> articles = articleRepository.findByKnowledgeBaseIdOrderByTitleAsc(base.getId()).stream()
				.map(article -> new KnowledgeResponses.ArticleSummary(
						article.getId(),
						article.getNumber(),
						article.getTitle(),
						article.getState() == null ? DRAFT : article.getState(),
						article.getVersion(),
						article.getViewCount(),
						article.getHelpfulCount(),
						article.getNotHelpfulCount(),
						base.getId(),
						base.getName(),
						article.getCategoryId(),
						article.getCategoryId() == null ? null : categoryNames.get(article.getCategoryId()),
						article.getUpdatedAt()
				))
				.toList();
		return new KnowledgeResponses.BaseResponse(
				base.getId(),
				base.getName(),
				base.getDetail(),
				base.isActive(),
				categories,
				articles,
				articles.size(),
				toAudienceRules(TARGET_BASE, base.getId())
		);
	}

	private KnowledgeResponses.ArticleResponse toArticle(KnowledgeArticle article) {
		KnowledgeBase base = baseRepository.findById(article.getKnowledgeBaseId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Knowledge base not found"));
		String categoryName = null;
		if (article.getCategoryId() != null) {
			categoryName = categoryRepository.findById(article.getCategoryId()).map(KnowledgeCategory::getName).orElse(null);
		}
		List<KnowledgeResponses.VersionSummary> versions = versionRepository.findByArticleIdOrderByVersionDesc(article.getId()).stream()
				.map(row -> new KnowledgeResponses.VersionSummary(row.getVersion(), row.getTitle(), row.getCreatedAt()))
				.toList();
		return new KnowledgeResponses.ArticleResponse(
				article.getId(),
				article.getNumber(),
				article.getTitle(),
				article.getBody(),
				article.getState() == null ? DRAFT : article.getState(),
				article.getVersion(),
				article.getViewCount(),
				article.getHelpfulCount(),
				article.getNotHelpfulCount(),
				base.getId(),
				base.getName(),
				article.getCategoryId(),
				categoryName,
				versions,
				toAudienceRules(TARGET_ARTICLE, article.getId()),
				article.getCreatedAt(),
				article.getUpdatedAt()
		);
	}

	private KnowledgeResponses.PublishedArticle toPublished(VisibleArticle visible, PlatformPrincipal principal) {
		KnowledgeArticle article = visible.article();
		Boolean mine = feedbackRepository.findByArticleIdAndUserId(article.getId(), principal.getUserId())
				.map(KnowledgeArticleFeedback::isHelpful)
				.orElse(null);
		return new KnowledgeResponses.PublishedArticle(
				article.getId(),
				article.getNumber(),
				article.getTitle(),
				article.getBody(),
				article.getVersion(),
				article.getViewCount(),
				article.getHelpfulCount(),
				article.getNotHelpfulCount(),
				mine,
				visible.base().getId(),
				visible.base().getName(),
				article.getCategoryId(),
				visible.categoryName()
		);
	}

	private VisibleArticle requireVisiblePublished(PlatformPrincipal principal, UUID articleId) {
		KnowledgeArticle article = articleRepository.findByIdAndInstanceId(articleId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found"));
		if (!PUBLISHED.equals(article.getState())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found");
		}
		KnowledgeBase base = baseRepository.findByIdAndInstanceId(article.getKnowledgeBaseId(), principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found"));
		if (!base.isActive()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found");
		}
		Set<UUID> groupIds = new HashSet<>(groupRepository.findIdsForMember(principal.getUserId(), principal.getInstanceId()));
		if (!audienceAllows(TARGET_BASE, base.getId(), principal, groupIds)
				|| !audienceAllows(TARGET_ARTICLE, article.getId(), principal, groupIds)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Article not found");
		}
		String categoryName = null;
		if (article.getCategoryId() != null) {
			categoryName = categoryRepository.findById(article.getCategoryId()).map(KnowledgeCategory::getName).orElse(null);
		}
		return new VisibleArticle(article, base, categoryName);
	}

	private List<KnowledgeResponses.AudienceRule> toAudienceRules(String targetKind, UUID targetId) {
		return audienceRepository.findByTargetKindAndTargetIdOrderByCreatedAtAsc(targetKind, targetId).stream()
				.map(rule -> {
					String groupName = null;
					if (rule.getGroupId() != null) {
						groupName = groupRepository.findById(rule.getGroupId()).map(PlatformGroup::getName).orElse(null);
					}
					return new KnowledgeResponses.AudienceRule(
							rule.getSubjectKind(),
							rule.getRoleName(),
							rule.getGroupId(),
							groupName
					);
				})
				.toList();
	}

	private String nextNumber(UUID instanceId) {
		long count = articleRepository.countByInstanceId(instanceId) + 1;
		return "KB" + String.format(Locale.ROOT, "%07d", count);
	}

	private KnowledgeBase requireBase(PlatformPrincipal principal, UUID baseId) {
		return baseRepository.findByIdAndInstanceId(baseId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Knowledge base not found"));
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!isAdmin(principal)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access is required");
		}
	}

	private boolean isAdmin(PlatformPrincipal principal) {
		return "ADMIN".equals(principal.getRole())
				|| (principal.getRoles() != null && principal.getRoles().contains("ADMIN"));
	}

	private record VisibleArticle(KnowledgeArticle article, KnowledgeBase base, String categoryName) {
	}

}
