package com.evcharging.auth;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	public static final String SUPER_ADMIN_EMAIL = "seeded-admin@example.com";
	public static final String SUPER_ADMIN_PASSWORD = "seeded-admin-1";

	@Bean
	@ServiceConnection
	public PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:17"));
	}

	@Bean
	public DynamicPropertyRegistrar signingKeyProperty() {
		return registry -> registry.add("auth.jwt.private-key", TestKeys::signingKeyBase64);
	}

	@Bean
	public DynamicPropertyRegistrar superAdminProperties() {
		return registry -> {
			registry.add("auth.super-admin.email", () -> SUPER_ADMIN_EMAIL);
			registry.add("auth.super-admin.password", () -> SUPER_ADMIN_PASSWORD);
		};
	}

}
