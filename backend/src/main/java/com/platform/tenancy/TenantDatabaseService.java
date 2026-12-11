package com.platform.tenancy;

import com.platform.catalog.Names;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TenantDatabaseService {

	private final CustomerInstanceRepository instances;
	private final JdbcTemplate sharedJdbc;
	private final String jdbcUrl;
	private final String username;
	private final String password;
	private final ConcurrentHashMap<String, HikariDataSource> pools = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<String, JdbcTemplate> templates = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, String> namesByInstance = new ConcurrentHashMap<>();

	public TenantDatabaseService(
			CustomerInstanceRepository instances,
			DataSource dataSource,
			@Value("${spring.datasource.url}") String jdbcUrl,
			@Value("${spring.datasource.username}") String username,
			@Value("${spring.datasource.password:}") String password
	) {
		this.instances = instances;
		this.sharedJdbc = new JdbcTemplate(dataSource);
		this.jdbcUrl = jdbcUrl;
		this.username = username;
		this.password = password == null ? "" : password;
	}

	public JdbcTemplate shared() {
		return sharedJdbc;
	}

	public JdbcTemplate forInstance(UUID instanceId) {
		String name = databaseName(instanceId);
		if (name == null || name.isBlank()) {
			return sharedJdbc;
		}
		return templates.computeIfAbsent(name, ignored -> new JdbcTemplate(pool(name)));
	}

	public String provision(String instanceSlug) {
		String code = Names.code(instanceSlug);
		if (code.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Instance name is required for a dedicated database");
		}
		String database = "platform_co_" + code.replace('-', '_');
		if (database.length() > 63) {
			database = database.substring(0, 63);
		}
		if (!database.matches("[a-z][a-z0-9_]{0,62}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to name a dedicated database for this company");
		}
		createDatabase(database);
		return database;
	}

	public void remember(UUID instanceId, String databaseName) {
		if (instanceId == null) {
			return;
		}
		if (databaseName == null || databaseName.isBlank()) {
			namesByInstance.remove(instanceId);
			return;
		}
		namesByInstance.put(instanceId, databaseName);
	}

	public String databaseName(UUID instanceId) {
		if (instanceId == null) {
			return null;
		}
		String cached = namesByInstance.get(instanceId);
		if (cached != null) {
			return cached;
		}
		return instances.findById(instanceId)
				.map(CustomerInstance::getDatabaseName)
				.map(name -> {
					if (name != null && !name.isBlank()) {
						namesByInstance.put(instanceId, name);
					}
					return name;
				})
				.orElse(null);
	}

	private HikariDataSource pool(String database) {
		return pools.computeIfAbsent(database, name -> {
			HikariConfig config = new HikariConfig();
			config.setJdbcUrl(urlFor(name));
			config.setUsername(username);
			config.setPassword(password);
			config.setMaximumPoolSize(3);
			config.setPoolName("tenant-" + name);
			return new HikariDataSource(config);
		});
	}

	private void createDatabase(String database) {
		String maintenanceUrl = urlFor("postgres");
		try (Connection connection = DriverManager.getConnection(maintenanceUrl, username, password)) {
			connection.setAutoCommit(true);
			if (exists(connection, database)) {
				return;
			}
			try (Statement statement = connection.createStatement()) {
				statement.execute("CREATE DATABASE " + database);
			}
		} catch (SQLException exception) {
			throw new ResponseStatusException(
					HttpStatus.BAD_GATEWAY,
					"Unable to create the company database",
					exception
			);
		}
	}

	private static boolean exists(Connection connection, String database) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(
				"SELECT 1 FROM pg_database WHERE datname = ?"
		)) {
			statement.setString(1, database);
			try (ResultSet rows = statement.executeQuery()) {
				return rows.next();
			}
		}
	}

	private String urlFor(String database) {
		int slash = jdbcUrl.lastIndexOf('/');
		if (slash < 0 || slash == jdbcUrl.length() - 1) {
			throw new IllegalStateException("spring.datasource.url must include a database name");
		}
		int query = jdbcUrl.indexOf('?', slash);
		if (query < 0) {
			return jdbcUrl.substring(0, slash + 1) + database;
		}
		return jdbcUrl.substring(0, slash + 1) + database + jdbcUrl.substring(query);
	}

	@PreDestroy
	void close() {
		pools.values().forEach(HikariDataSource::close);
		pools.clear();
		templates.clear();
		namesByInstance.clear();
	}

}
