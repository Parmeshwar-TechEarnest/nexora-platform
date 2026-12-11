package com.platform.config;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.io.IOException;

public final class EmbeddedDatabase {

	private static EmbeddedPostgres postgres;

	private EmbeddedDatabase() {
	}

	public static synchronized void start() {
		if (postgres != null) {
			return;
		}
		try {
			postgres = EmbeddedPostgres.builder().start();
		} catch (IOException exception) {
			throw new IllegalStateException("Unable to start the embedded PostgreSQL database", exception);
		}
		System.setProperty("spring.datasource.url", postgres.getJdbcUrl("postgres", "postgres"));
		System.setProperty("spring.datasource.username", "postgres");
		System.setProperty("spring.datasource.password", "");
	}

}
