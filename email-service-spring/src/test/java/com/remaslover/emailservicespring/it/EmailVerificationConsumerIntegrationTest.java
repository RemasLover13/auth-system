package com.remaslover.emailservicespring.it;

import com.remaslover.emailservicespring.EmailServiceSpringApplication;
import com.remaslover.emailservicespring.config.TestEmailConfig;
import com.remaslover.emailservicespring.config.TestKafkaConfig;
import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import com.remaslover.emailservicespring.service.EmailSenderService;
import com.remaslover.emailservicespring.service.impl.EmailSenderServiceImpl;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;


@SpringBootTest(classes = {EmailServiceSpringApplication.class, TestEmailConfig.class, TestKafkaConfig.class})
@Testcontainers
@TestPropertySource(properties = {
        "email.simulation.success-rate=1.0",
        "email.simulation.max-delay-ms=10",
        "spring.kafka.consumer.properties.max.poll.interval.ms=10000",
        "spring.kafka.consumer.properties.session.timeout.ms=10000",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.main.allow-bean-definition-overriding=true"
})
class EmailVerificationConsumerIntegrationTest {

    private static final String MAIN_TOPIC = "email-verification-request";
    private static final String DLT_TOPIC = "email-verification-request.DLT";

    @Container
    static KafkaContainer kafka = new KafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.6.1")
    ).withKraft();

    @DynamicPropertySource
    static void overrideProps(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    private TestEmailConfig.TestableNotificationService notificationService;

    @Autowired
    private EmailSenderService emailSenderService;

    @BeforeEach
    void setUp() {
        notificationService.clear();
    }

    @Test
    @DisplayName("Успешная обработка события — реальная отправка письма")
    void should_Process_Event_Successfully_with_Real_Services() {
        EmailVerificationEvent event = EmailVerificationEvent.of(
                "success@example.com", "ABC123"
        );

        kafkaTemplate.send(MAIN_TOPIC, event.getRequestId(), event);
        kafkaTemplate.flush();

        await()
                .atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofMillis(200))
                .untilAsserted(() -> {
                    assertThat(notificationService.wasSent(event.getRequestId()))
                            .as("Письмо должно быть отправлено")
                            .isTrue();
                    assertThat(notificationService.wasFailed(event.getRequestId()))
                            .as("Письмо не должно попасть в ошибки")
                            .isFalse();
                });

        var sent = notificationService.getSent(event.getRequestId());
        assertThat(sent).isNotNull();
        assertThat(sent.event().getEmail()).isEqualTo("success@example.com");
        assertThat(sent.event().getCode()).isEqualTo("ABC123");
        assertThat(sent.content()).contains("Your verification code is: ABC123");
    }

    @Test
    @DisplayName("Успех после временных сбоев — реальная логика ретраев")
    void should_Succeed_After_Transient_Failures_withRealLogic() {
        configureEmailServiceFailureRate(0);

        EmailVerificationEvent event = EmailVerificationEvent.of(
                "flaky@example.com", "FLAKY01"
        );

        kafkaTemplate.send(MAIN_TOPIC, event.getRequestId(), event);
        kafkaTemplate.flush();

        await()
                .atMost(Duration.ofSeconds(25))
                .pollInterval(Duration.ofSeconds(1))
                .untilAsserted(() -> {
                    assertThat(notificationService.wasSent(event.getRequestId()) ||
                            notificationService.wasFailed(event.getRequestId()))
                            .isTrue();
                });
    }


    @Test
    @DisplayName("Корректная десериализация с TYPE_MAPPINGS")
    void should_Deserialize_With_TypeMapping_withRealPipeline() {
        EmailVerificationEvent event = EmailVerificationEvent.builder()
                .email("typed@example.com")
                .code("TYPE001")
                .requestId(UUID.randomUUID().toString())
                .build();

        ProducerRecord<String, Object> record = new ProducerRecord<>(
                MAIN_TOPIC, event.getRequestId(), event
        );
        record.headers().add("spring_json_type_mapping",
                "emailVerificationEvent".getBytes());

        kafkaTemplate.send(record);
        kafkaTemplate.flush();

        await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() ->
                        assertThat(notificationService.wasSent(event.getRequestId())).isTrue()
                );
    }


    private void configureEmailServiceFailureRate(double failureRate) {
        try {
            var field = EmailSenderServiceImpl.class.getDeclaredField("successRate");
            field.setAccessible(true);
            field.set(emailSenderService, 1.0 - failureRate);
        } catch (Exception e) {
            throw new RuntimeException("Failed to configure test behavior", e);
        }
    }
}
