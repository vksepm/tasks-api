package com.example.tasks.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Shared PostgreSQL 17 container for tests. Exposed as a Spring-managed
 * container bean so its lifecycle follows the cached application context, as
 * recommended by the Spring Boot Testcontainers documentation:
 * https://docs.spring.io/spring-boot/4.0/reference/testing/testcontainers.html
 */
public final class PostgresTestSupport {

	private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
			DockerImageName.parse("postgres:17-alpine"));

	private PostgresTestSupport() {
	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Configuration {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return POSTGRES;
		}

	}

}
