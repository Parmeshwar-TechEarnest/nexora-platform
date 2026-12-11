package com.platform.catalog;

import com.platform.conditions.SqlPredicate;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.tenancy.TenantDatabaseService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class PhysicalTableStore {

	private final TenantDatabaseService databases;

	public PhysicalTableStore(TenantDatabaseService databases) {
		this.databases = databases;
	}

	public void create(String storageName, List<FieldDefinition> columns, UUID instanceId) {
		JdbcTemplate jdbc = databases.forInstance(instanceId);
		String table = quote(storageName);
		jdbc.execute("""
				CREATE TABLE %s (
				    id UUID PRIMARY KEY,
				    instance_id UUID NOT NULL,
				    created_at TIMESTAMPTZ NOT NULL,
				    created_by UUID NOT NULL,
				    updated_at TIMESTAMPTZ NOT NULL,
				    updated_by UUID NOT NULL,
				    update_count INTEGER NOT NULL,
				    active BOOLEAN NOT NULL
				)
				""".formatted(table));
		jdbc.execute("CREATE INDEX " + quote(storageName + "_instance") + " ON " + table + " (instance_id)");
		for (FieldDefinition column : columns) {
			addColumn(storageName, column, instanceId);
		}
	}

	public void addColumn(String storageName, FieldDefinition field, UUID instanceId) {
		JdbcTemplate jdbc = databases.forInstance(instanceId);
		if (field.getFieldType() == FieldType.JOURNAL || columnExists(jdbc, storageName, field.getName())) {
			return;
		}
		jdbc.execute("ALTER TABLE " + quote(storageName) + " ADD COLUMN " + quote(field.getName()) + " " + sqlType(field.getFieldType()));
	}

	public StoredRecord insert(
			String storageName,
			UUID instanceId,
			UUID userId,
			List<FieldDefinition> columns,
			Map<String, Object> values
	) {
		UUID id = UUID.randomUUID();
		Instant now = Instant.now();
		List<String> names = new ArrayList<>(List.of(
				"id", "instance_id", "created_at", "created_by", "updated_at", "updated_by", "update_count", "active"
		));
		List<Object> args = new ArrayList<>();
		List<Integer> types = new ArrayList<>();
		args.add(id);
		types.add(Types.OTHER);
		args.add(instanceId);
		types.add(Types.OTHER);
		args.add(Timestamp.from(now));
		types.add(Types.TIMESTAMP_WITH_TIMEZONE);
		args.add(userId);
		types.add(Types.OTHER);
		args.add(Timestamp.from(now));
		types.add(Types.TIMESTAMP_WITH_TIMEZONE);
		args.add(userId);
		types.add(Types.OTHER);
		args.add(1);
		types.add(Types.INTEGER);
		args.add(true);
		types.add(Types.BOOLEAN);
		for (FieldDefinition column : stored(columns)) {
			names.add(column.getName());
			args.add(values.get(column.getName()));
			types.add(jdbcType(column.getFieldType()));
		}
		String sql = "INSERT INTO " + quote(storageName)
				+ " (" + String.join(", ", names.stream().map(PhysicalTableStore::quote).toList()) + ") VALUES ("
				+ String.join(", ", names.stream().map(ignored -> "?").toList()) + ")";
		update(databases.forInstance(instanceId), sql, args, types);
		return new StoredRecord(id, display(columns, values), now, now, userId, userId, 1, true);
	}

	public StoredRecord update(
			String storageName,
			UUID instanceId,
			UUID userId,
			UUID recordId,
			List<FieldDefinition> columns,
			Map<String, Object> values
	) {
		Instant now = Instant.now();
		StringBuilder sql = new StringBuilder("UPDATE ").append(quote(storageName))
				.append(" SET updated_at = ?, updated_by = ?, update_count = update_count + 1");
		List<Object> args = new ArrayList<>();
		List<Integer> types = new ArrayList<>();
		args.add(Timestamp.from(now));
		types.add(Types.TIMESTAMP_WITH_TIMEZONE);
		args.add(userId);
		types.add(Types.OTHER);
		for (FieldDefinition column : stored(columns)) {
			sql.append(", ").append(quote(column.getName())).append(" = ?");
			args.add(values.get(column.getName()));
			types.add(jdbcType(column.getFieldType()));
		}
		sql.append(" WHERE id = ? AND instance_id = ? AND active = true");
		args.add(recordId);
		types.add(Types.OTHER);
		args.add(instanceId);
		types.add(Types.OTHER);
		int changed = update(databases.forInstance(instanceId), sql.toString(), args, types);
		if (changed == 0) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		StoredRecord current = find(storageName, instanceId, recordId, columns);
		return new StoredRecord(
				current.id(),
				display(columns, values),
				current.createdAt(),
				now,
				current.createdBy(),
				userId,
				current.updateCount(),
				current.active()
		);
	}

	public List<StoredRecord> list(String storageName, UUID instanceId, List<FieldDefinition> columns) {
		return list(storageName, instanceId, columns, ListQuery.newestFirst(), SqlPredicate.none());
	}

	public List<StoredRecord> list(String storageName, UUID instanceId, List<FieldDefinition> columns, ListQuery query) {
		return list(storageName, instanceId, columns, query, SqlPredicate.none());
	}

	public List<StoredRecord> list(
			String storageName,
			UUID instanceId,
			List<FieldDefinition> columns,
			ListQuery query,
			SqlPredicate rowAccess
	) {
		ListQuery safeQuery = query == null ? ListQuery.newestFirst() : query;
		StringBuilder sql = new StringBuilder(selectClause(columns));
		sql.append(" FROM ").append(quote(storageName)).append(" WHERE instance_id = ? AND active = true");
		List<Object> args = new ArrayList<>();
		args.add(instanceId);
		if (safeQuery.filterColumn() != null && safeQuery.filterValue() != null) {
			sql.append(" AND ").append(quote(safeQuery.filterColumn())).append(" = ?");
			args.add(safeQuery.filterValue());
		}
		if (rowAccess != null && !rowAccess.empty()) {
			sql.append(" AND (").append(rowAccess.sql()).append(")");
			args.addAll(rowAccess.args());
		}
		if (safeQuery.sortColumn() != null) {
			sql.append(" ORDER BY ").append(quote(safeQuery.sortColumn()))
					.append(safeQuery.ascending() ? " ASC" : " DESC")
					.append(" NULLS LAST, created_at DESC");
		} else {
			sql.append(" ORDER BY created_at DESC");
		}
		return databases.forInstance(instanceId).query(sql.toString(), (rs, row) -> read(rs, columns), args.toArray());
	}

	public List<StoredRecord> search(
			String storageName,
			UUID instanceId,
			List<FieldDefinition> columns,
			List<String> textColumns,
			String needle,
			SqlPredicate rowAccess,
			int limit
	) {
		List<String> searchable = textColumns == null ? List.of() : textColumns.stream()
				.filter(name -> name != null && name.matches("[a-z0-9_]{1,63}"))
				.distinct()
				.toList();
		if (searchable.isEmpty() || needle == null || needle.isBlank() || limit <= 0) {
			return List.of();
		}
		StringBuilder sql = new StringBuilder(selectClause(columns));
		sql.append(" FROM ").append(quote(storageName)).append(" WHERE instance_id = ? AND active = true AND (");
		List<Object> args = new ArrayList<>();
		args.add(instanceId);
		String pattern = "%" + like(needle) + "%";
		for (int index = 0; index < searchable.size(); index++) {
			if (index > 0) {
				sql.append(" OR ");
			}
			sql.append("CAST(").append(quote(searchable.get(index))).append(" AS TEXT) ILIKE ? ESCAPE '\\'");
			args.add(pattern);
		}
		sql.append(")");
		if (rowAccess != null && !rowAccess.empty()) {
			sql.append(" AND (").append(rowAccess.sql()).append(")");
			args.addAll(rowAccess.args());
		}
		sql.append(" ORDER BY created_at DESC LIMIT ?");
		args.add(limit);
		return databases.forInstance(instanceId).query(sql.toString(), (rs, row) -> read(rs, columns), args.toArray());
	}

	public StoredRecord require(String storageName, UUID instanceId, UUID recordId, List<FieldDefinition> columns) {
		StringBuilder sql = new StringBuilder(selectClause(columns));
		sql.append(" FROM ").append(quote(storageName)).append(" WHERE instance_id = ? AND id = ?");
		List<StoredRecord> rows = databases.forInstance(instanceId)
				.query(sql.toString(), (rs, row) -> read(rs, columns), instanceId, recordId);
		if (rows.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		return rows.get(0);
	}

	public void deactivate(String storageName, UUID instanceId, UUID userId, UUID recordId) {
		Instant now = Instant.now();
		List<Object> args = List.of(Timestamp.from(now), userId, recordId, instanceId);
		List<Integer> types = List.of(Types.TIMESTAMP_WITH_TIMEZONE, Types.OTHER, Types.OTHER, Types.OTHER);
		int changed = update(
				databases.forInstance(instanceId),
				"UPDATE " + quote(storageName)
						+ " SET active = false, updated_at = ?, updated_by = ?, update_count = update_count + 1"
						+ " WHERE id = ? AND instance_id = ? AND active = true",
				args,
				types
		);
		if (changed == 0) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
	}

	public boolean exists(String storageName, UUID recordId, UUID instanceId) {
		Integer count = databases.forInstance(instanceId).queryForObject(
				"SELECT COUNT(*) FROM " + quote(storageName) + " WHERE id = ? AND instance_id = ? AND active = true",
				Integer.class,
				recordId,
				instanceId
		);
		return count != null && count > 0;
	}

	public void addJournal(UUID tableId, UUID recordId, String fieldName, String body, UUID userId) {
		databases.shared().update(
				"""
				INSERT INTO record_journal (id, table_id, record_id, field_name, body, created_by, created_at)
				VALUES (?, ?, ?, ?, ?, ?, ?)
				""",
				UUID.randomUUID(),
				tableId,
				recordId,
				fieldName,
				body,
				userId,
				Timestamp.from(Instant.now())
		);
	}

	public Map<UUID, Map<String, String>> latestJournals(UUID tableId) {
		Map<UUID, Map<String, String>> latest = new LinkedHashMap<>();
		databases.shared().query(
				"""
				SELECT DISTINCT ON (record_id, field_name) record_id, field_name, body
				FROM record_journal
				WHERE table_id = ?
				ORDER BY record_id, field_name, created_at DESC
				""",
				(ResultSet rs) -> {
					UUID recordId = uuid(rs.getObject("record_id"));
					latest.computeIfAbsent(recordId, ignored -> new LinkedHashMap<>()).put(rs.getString("field_name"), rs.getString("body"));
				},
				tableId
		);
		return latest;
	}

	public List<StoredJournal> journalsFor(UUID tableId, UUID recordId) {
		return databases.shared().query(
				"""
				SELECT j.field_name, j.body, j.created_at, u.display_name
				FROM record_journal j
				JOIN platform_user u ON u.id = j.created_by
				WHERE j.table_id = ? AND j.record_id = ?
				ORDER BY j.created_at ASC
				""",
				(rs, row) -> new StoredJournal(
						rs.getString("field_name"),
						rs.getString("body"),
						rs.getTimestamp("created_at").toInstant(),
						rs.getString("display_name")
				),
				tableId,
				recordId
		);
	}

	private StoredRecord find(String storageName, UUID instanceId, UUID recordId, List<FieldDefinition> columns) {
		return list(storageName, instanceId, columns).stream()
				.filter(record -> record.id().equals(recordId))
				.findFirst()
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found"));
	}

	private static String selectClause(List<FieldDefinition> columns) {
		StringBuilder sql = new StringBuilder(
				"SELECT id, created_at, created_by, updated_at, updated_by, update_count, active"
		);
		for (FieldDefinition column : stored(columns)) {
			sql.append(", ").append(quote(column.getName()));
		}
		return sql.toString();
	}

	private StoredRecord read(ResultSet rs, List<FieldDefinition> columns) throws SQLException {
		Map<String, String> values = new LinkedHashMap<>();
		for (FieldDefinition column : stored(columns)) {
			if (column.getFieldType() == FieldType.DATE) {
				String text = rs.getString(column.getName());
				values.put(column.getName(), text == null ? "" : text);
			} else {
				values.put(column.getName(), asText(rs.getObject(column.getName())));
			}
		}
		return new StoredRecord(
				uuid(rs.getObject("id")),
				values,
				rs.getTimestamp("created_at").toInstant(),
				rs.getTimestamp("updated_at").toInstant(),
				uuid(rs.getObject("created_by")),
				uuid(rs.getObject("updated_by")),
				rs.getInt("update_count"),
				rs.getBoolean("active")
		);
	}

	private int update(JdbcTemplate jdbc, String sql, List<Object> args, List<Integer> types) {
		return jdbc.update(sql, (PreparedStatement statement) -> {
			for (int index = 0; index < args.size(); index++) {
				Object value = args.get(index);
				int type = types.get(index);
				if (value == null) {
					statement.setNull(index + 1, type);
				} else {
					statement.setObject(index + 1, value);
				}
			}
		});
	}

	private boolean columnExists(JdbcTemplate jdbc, String storageName, String column) {
		Integer count = jdbc.queryForObject(
				"""
				SELECT COUNT(*) FROM information_schema.columns
				WHERE table_schema = 'public' AND table_name = ? AND column_name = ?
				""",
				Integer.class,
				storageName,
				column
		);
		return count != null && count > 0;
	}

	private static List<FieldDefinition> stored(List<FieldDefinition> columns) {
		return columns.stream().filter(column -> column.getFieldType() != FieldType.JOURNAL).toList();
	}

	private static Map<String, String> display(List<FieldDefinition> columns, Map<String, Object> values) {
		Map<String, String> display = new LinkedHashMap<>();
		for (FieldDefinition column : stored(columns)) {
			display.put(column.getName(), asText(values.get(column.getName())));
		}
		return display;
	}

	private static String asText(Object value) {
		if (value == null) {
			return "";
		}
		if (value instanceof Boolean flag) {
			return flag.toString();
		}
		if (value instanceof BigDecimal number) {
			return number.stripTrailingZeros().toPlainString();
		}
		if (value instanceof Date date) {
			return date.toLocalDate().toString();
		}
		if (value instanceof Timestamp timestamp) {
			return timestamp.toInstant().toString();
		}
		if (value instanceof OffsetDateTime dateTime) {
			return dateTime.toInstant().toString();
		}
		if (value instanceof Instant instant) {
			return instant.toString();
		}
		if (value instanceof LocalDate date) {
			return date.toString();
		}
		return value.toString();
	}

	private static UUID uuid(Object value) {
		if (value instanceof UUID id) {
			return id;
		}
		return UUID.fromString(value.toString());
	}

	static String quote(String identifier) {
		if (identifier == null || !identifier.matches("[a-z0-9_]{1,63}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid name " + identifier);
		}
		return "\"" + identifier + "\"";
	}

	private static String like(String value) {
		return value
				.replace("\\", "\\\\")
				.replace("%", "\\%")
				.replace("_", "\\_");
	}

	private static String sqlType(FieldType type) {
		return switch (type) {
			case TEXT -> "TEXT";
			case NUMBER -> "NUMERIC";
			case DATE -> "DATE";
			case DATE_TIME -> "TIMESTAMPTZ";
			case BOOLEAN -> "BOOLEAN";
			case CHOICE -> "VARCHAR(200)";
			case REFERENCE -> "UUID";
			case JOURNAL -> throw new IllegalStateException("A journal field is stored as entries");
		};
	}

	private static int jdbcType(FieldType type) {
		return switch (type) {
			case TEXT, CHOICE -> Types.VARCHAR;
			case NUMBER -> Types.NUMERIC;
			case DATE -> Types.DATE;
			case DATE_TIME -> Types.TIMESTAMP_WITH_TIMEZONE;
			case BOOLEAN -> Types.BOOLEAN;
			case REFERENCE -> Types.OTHER;
			case JOURNAL -> throw new IllegalStateException("A journal field is stored as entries");
		};
	}

	public record StoredRecord(
			UUID id,
			Map<String, String> values,
			Instant createdAt,
			Instant updatedAt,
			UUID createdBy,
			UUID updatedBy,
			int updateCount,
			boolean active
	) {
	}

	public record StoredJournal(
			String fieldName,
			String body,
			Instant createdAt,
			String author
	) {
	}

}
