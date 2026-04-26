package com.remaslover.authservice.it.config;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
public abstract class AbstractIntegrationTest {

    protected static final PostgreSQLContainer<?> postgres = SharedPostgresContainer.INSTANCE;

    @Container
    static final KafkaContainer kafka = new KafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.5.0")
    );

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.r2dbc.url", () ->
                "r2dbc:postgresql://%s:%d/%s".formatted(
                        postgres.getHost(),
                        postgres.getMappedPort(5432),
                        "testdb"
                )
        );
        registry.add("spring.r2dbc.username", postgres::getUsername);
        registry.add("spring.r2dbc.password", postgres::getPassword);

        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.sql.init.mode", () -> "always");
        registry.add("spring.sql.init.schema-locations", () -> "classpath:schema.sql");

        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("kafka.topics.email-verification.name", () -> "email-verification-request");
        registry.add("kafka.topics.email-verification.partitions", () -> "1");
        registry.add("kafka.topics.email-verification.replicas", () -> "1");

        registry.add("jwt.secret", () ->
                "2e38b90ff061faa9522fa42be5919268b6ab87a5c2f2eeae9ecd0ae4b51d74e4"
        );
        registry.add("jwt.access-token-ttl", () -> "3600");
        registry.add("jwt.refresh-token-ttl", () -> "604800");
    }
}
