package com.platform.scripts;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.catalog.TableSummaryResponse;
import com.platform.conditions.Condition;
import com.platform.domain.ScriptInclude;
import com.platform.domain.ScriptIncludeRepository;
import com.platform.domain.ScriptLog;
import com.platform.domain.ScriptLogRepository;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import com.platform.records.SaveRecordRequest;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ScriptEngineService {

	private final ScriptIncludeRepository includes;
	private final ScriptLogRepository logs;
	private final CatalogService catalogService;
	private final RecordService recordService;

	public ScriptEngineService(
			ScriptIncludeRepository includes,
			ScriptLogRepository logs,
			CatalogService catalogService,
			RecordService recordService
	) {
		this.includes = includes;
		this.logs = logs;
		this.catalogService = catalogService;
		this.recordService = recordService;
	}

	@Transactional
	public ScriptResponses.RunScriptResponse run(PlatformPrincipal principal, ScriptRequests.RunScriptRequest request) {
		requireAdmin(principal);
		String sourceName = request.sourceName() == null || request.sourceName().isBlank()
				? "Background Script"
				: request.sourceName().trim();
		List<String> output = new ArrayList<>();

		Context cx = Context.enter();
		try {
			cx.setOptimizationLevel(-1);
			Scriptable scope = cx.initStandardObjects();
			ScriptableObject.putProperty(scope, "gs", Context.javaToJS(new GsBridge(principal, sourceName, output), scope));
			ScriptableObject.putProperty(scope, "GlideRecordFactory", Context.javaToJS(new GlideRecordFactory(principal), scope));
			cx.evaluateString(scope, "function GlideRecord(t) { return GlideRecordFactory.create(t); }", "bootstrap", 1, null);

			Object raw = cx.evaluateString(scope, request.script(), sourceName, 1, null);
			String result = raw == null || raw == Context.getUndefinedValue() ? "" : Context.toString(raw);
			return new ScriptResponses.RunScriptResponse(true, result, "", output);
		} catch (Exception ex) {
			log(principal, "BACKGROUND_SCRIPT", sourceName, "ERROR", ex.getMessage() == null ? ex.toString() : ex.getMessage());
			return new ScriptResponses.RunScriptResponse(false, "", ex.getMessage(), output);
		} finally {
			Context.exit();
		}
	}

	@Transactional(readOnly = true)
	public List<ScriptResponses.ScriptIncludeResponse> listIncludes(PlatformPrincipal principal) {
		requireAdmin(principal);
		return includes.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(this::toIncludeResponse)
				.toList();
	}

	@Transactional
	public ScriptResponses.ScriptIncludeResponse saveInclude(
			PlatformPrincipal principal,
			ScriptRequests.SaveScriptIncludeRequest request
	) {
		requireAdmin(principal);
		Instant now = Instant.now();
		ScriptInclude entity = new ScriptInclude();
		entity.setId(UUID.randomUUID());
		entity.setInstanceId(principal.getInstanceId());
		entity.setName(request.name().trim());
		entity.setApiName(request.apiName().trim());
		entity.setDescription(request.description() == null ? "" : request.description().trim());
		entity.setScript(request.script());
		entity.setClientCallable(request.clientCallable());
		entity.setActive(true);
		entity.setCreatedAt(now);
		entity.setUpdatedAt(now);
		includes.save(entity);
		return toIncludeResponse(entity);
	}

	@Transactional(readOnly = true)
	public List<ScriptResponses.ScriptLogResponse> listLogs(PlatformPrincipal principal) {
		requireAdmin(principal);
		return logs.findTop50ByInstanceIdOrderByCreatedAtDesc(principal.getInstanceId()).stream()
				.map(l -> new ScriptResponses.ScriptLogResponse(
						l.getId(), l.getSourceType(), l.getSourceName(), l.getLevel(), l.getMessage(), l.getCreatedAt()
				))
				.toList();
	}

	@Transactional
	public ScriptResponses.RunScriptResponse runGlideAjax(
			PlatformPrincipal principal,
			ScriptRequests.GlideAjaxRequest request
	) {
		ScriptInclude include = includes.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.filter(s -> s.isClientCallable() && s.isActive()
						&& (s.getApiName().equalsIgnoreCase(request.scriptIncludeName().trim())
						|| s.getName().equalsIgnoreCase(request.scriptIncludeName().trim())))
				.findFirst()
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client-callable Script Include not found"));

		List<String> output = new ArrayList<>();
		Context cx = Context.enter();
		try {
			cx.setOptimizationLevel(-1);
			Scriptable scope = cx.initStandardObjects();
			ScriptableObject.putProperty(scope, "gs", Context.javaToJS(new GsBridge(principal, include.getApiName(), output), scope));
			ScriptableObject.putProperty(scope, "params", Context.javaToJS(request.params() == null ? Map.of() : request.params(), scope));
			cx.evaluateString(scope, include.getScript(), include.getApiName(), 1, null);
			Object raw = cx.evaluateString(scope, request.methodName().trim() + "(params);", "glide-ajax", 1, null);
			String result = raw == null || raw == Context.getUndefinedValue() ? "" : Context.toString(raw);
			return new ScriptResponses.RunScriptResponse(true, result, "", output);
		} catch (Exception ex) {
			return new ScriptResponses.RunScriptResponse(false, "", ex.getMessage(), output);
		} finally {
			Context.exit();
		}
	}

	private void log(PlatformPrincipal principal, String sourceType, String sourceName, String level, String message) {
		ScriptLog entry = new ScriptLog();
		entry.setId(UUID.randomUUID());
		entry.setInstanceId(principal.getInstanceId());
		entry.setSourceType(sourceType);
		entry.setSourceName(sourceName);
		entry.setLevel(level);
		entry.setMessage(message == null ? "" : message);
		entry.setCreatedAt(Instant.now());
		logs.save(entry);
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equalsIgnoreCase(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
		}
	}

	private ScriptResponses.ScriptIncludeResponse toIncludeResponse(ScriptInclude e) {
		return new ScriptResponses.ScriptIncludeResponse(
				e.getId(), e.getName(), e.getApiName(), e.getDescription(),
				e.getScript(), e.isClientCallable(), e.isActive(), e.getUpdatedAt()
		);
	}

	public class GsBridge {
		private final PlatformPrincipal principal;
		private final String sourceName;
		private final List<String> output;

		GsBridge(PlatformPrincipal principal, String sourceName, List<String> output) {
			this.principal = principal;
			this.sourceName = sourceName;
			this.output = output;
		}

		public void info(String message) {
			output.add("[INFO] " + message);
			log(principal, "BACKGROUND_SCRIPT", sourceName, "INFO", message);
		}

		public void warn(String message) {
			output.add("[WARN] " + message);
			log(principal, "BACKGROUND_SCRIPT", sourceName, "WARN", message);
		}

		public void error(String message) {
			output.add("[ERROR] " + message);
			log(principal, "BACKGROUND_SCRIPT", sourceName, "ERROR", message);
		}

		public String now() {
			return Instant.now().toString();
		}
	}

	public class GlideRecordFactory {
		private final PlatformPrincipal principal;

		GlideRecordFactory(PlatformPrincipal principal) {
			this.principal = principal;
		}

		public GlideRecordBridge create(String tableNameOrLabel) {
			return new GlideRecordBridge(principal, tableNameOrLabel);
		}
	}

	public class GlideRecordBridge {
		private final PlatformPrincipal principal;
		private final TableSummaryResponse table;
		private final List<Condition> conditions = new ArrayList<>();
		private final Map<String, String> pendingValues = new LinkedHashMap<>();
		private List<RecordResponse> rows = List.of();
		private int cursor = -1;

		GlideRecordBridge(PlatformPrincipal principal, String tableNameOrLabel) {
			this.principal = principal;
			this.table = catalogService.listTables(principal).stream()
					.filter(t -> t.label().equalsIgnoreCase(tableNameOrLabel))
					.findFirst()
					.orElseThrow(() -> new IllegalArgumentException("Unknown table: " + tableNameOrLabel));
		}

		public void addQuery(String field, String value) {
			conditions.add(new Condition(field, "EQUALS", value));
		}

		public void query() {
			rows = recordService.list(principal, table.id(), conditions);
			cursor = -1;
		}

		public boolean next() {
			cursor++;
			if (cursor < rows.size()) {
				pendingValues.clear();
				pendingValues.putAll(rows.get(cursor).values());
				return true;
			}
			return false;
		}

		public String getValue(String field) {
			if (cursor >= 0 && cursor < rows.size()) {
				return rows.get(cursor).values().getOrDefault(field, "");
			}
			return pendingValues.getOrDefault(field, "");
		}

		public void setValue(String field, String value) {
			pendingValues.put(field, value);
		}

		public String insert() {
			RecordResponse created = recordService.create(principal, table.id(), new SaveRecordRequest(pendingValues));
			return created.id().toString();
		}

		public void update() {
			if (cursor >= 0 && cursor < rows.size()) {
				recordService.update(principal, table.id(), rows.get(cursor).id(), new SaveRecordRequest(pendingValues));
			}
		}
	}
}
