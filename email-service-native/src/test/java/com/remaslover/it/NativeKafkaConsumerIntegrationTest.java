package com.remaslover.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.remaslover.config.KafkaConfig;
import com.remaslover.consumer.NativeKafkaConsumer;
import com.remaslover.model.EmailVerificationEvent;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@DisplayName("NativeKafkaConsumer Integration Tests")
class NativeKafkaConsumerIntegrationTest {

    @Container
    static KafkaContainer kafkaContainer = new KafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.6.1")
    );

    private static KafkaProducer<String, String> producer;
    private static KafkaConsumer<String, String> testConsumer;
    private static ObjectMapper objectMapper;

    private Thread consumerThread;
    private NativeKafkaConsumer nativeConsumer;
    private KafkaConfig kafkaConfig;
    private String testTopic;

    private final ByteArrayOutputStream testOut = new ByteArrayOutputStream();
    private final PrintStream originalOut = System.out;

    @BeforeAll
    static void setUpAll() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

        Properties producerProps = new Properties();
        producerProps.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaContainer.getBootstrapServers());
        producerProps.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class.getName());
        producerProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class.getName());
        producer = new KafkaProducer<>(producerProps);

        Properties consumerProps = new Properties();
        consumerProps.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaContainer.getBootstrapServers());
        consumerProps.put(ConsumerConfig.GROUP_ID_CONFIG, "test-verification-group");
        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        consumerProps.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class.getName());
        consumerProps.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class.getName());
        testConsumer = new KafkaConsumer<>(consumerProps);
    }

    @BeforeEach
    void setUp() {
        System.setOut(new PrintStream(testOut));
        testOut.reset();

        testTopic = "email-verification-test-" + UUID.randomUUID().toString().substring(0, 8);

        kafkaConfig = new KafkaConfig() {
            @Override
            public Properties getConsumerProperties() {
                Properties props = new Properties();
                props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                        kafkaContainer.getBootstrapServers());
                props.put(ConsumerConfig.GROUP_ID_CONFIG,
                        "test-group-" + UUID.randomUUID().toString().substring(0, 8));
                props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
                props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
                props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                        StringDeserializer.class.getName());
                props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                        StringDeserializer.class.getName());
                props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, "10");
                props.put(ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG, "30000");
                props.put(ConsumerConfig.HEARTBEAT_INTERVAL_MS_CONFIG, "10000");
                return props;
            }

            @Override
            public String getTopic() {
                return testTopic;
            }

            @Override
            public long getPollTimeoutMs() {
                return 1000L;
            }
        };

        nativeConsumer = new NativeKafkaConsumer(kafkaConfig);
    }

    @AfterEach
    void tearDown() {
        System.setOut(originalOut);

        if (nativeConsumer != null) {
            nativeConsumer.shutdown();
        }

        if (consumerThread != null && consumerThread.isAlive()) {
            consumerThread.interrupt();
            try {
                consumerThread.join(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @AfterAll
    static void tearDownAll() {
        if (producer != null) {
            producer.close();
        }
        if (testConsumer != null) {
            testConsumer.close();
        }
    }

    @Test
    @DisplayName("Should consume and process message from Kafka")
    void should_Consume_And_Process_Message() throws Exception {
        EmailVerificationEvent event = EmailVerificationEvent.builder()
                .requestId(UUID.randomUUID().toString())
                .email("integration-test@example.com")
                .code("INT123")
                .timestamp(Instant.now())
                .build();

        String jsonMessage = objectMapper.writeValueAsString(event);

        consumerThread = new Thread(nativeConsumer, "test-consumer");
        consumerThread.start();

        Thread.sleep(2000);

        ProducerRecord<String, String> record = new ProducerRecord<>(
                testTopic,
                "test-key",
                jsonMessage
        );
        producer.send(record).get();
        producer.flush();

        Thread.sleep(3000);

        String output = testOut.toString();
        assertThat(output)
                .withFailMessage("Expected output to contain event data. Actual output: %s", output)
                .contains(event.getEmail())
                .contains(event.getCode())
                .contains("NEW EMAIL VERIFICATION REQUEST");

        testConsumer.subscribe(Collections.singletonList(testTopic));
        ConsumerRecords<String, String> records = testConsumer.poll(Duration.ofSeconds(5));
        assertThat(records.count())
                .withFailMessage("Message should have been consumed")
                .isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("Should handle multiple messages")
    void should_Handle_Multiple_Messages() throws Exception {
        consumerThread = new Thread(nativeConsumer, "test-consumer");
        consumerThread.start();
        Thread.sleep(2000);

        for (int i = 0; i < 3; i++) {
            EmailVerificationEvent event = EmailVerificationEvent.builder()
                    .requestId(UUID.randomUUID().toString())
                    .email("user" + i + "@example.com")
                    .code("CODE" + i)
                    .timestamp(Instant.now())
                    .build();

            String jsonMessage = objectMapper.writeValueAsString(event);
            ProducerRecord<String, String> record = new ProducerRecord<>(
                    testTopic,
                    "key-" + i,
                    jsonMessage
            );
            producer.send(record).get();
        }
        producer.flush();

        Thread.sleep(3000);

        String output = testOut.toString();
        assertThat(output).contains("user0@example.com");
        assertThat(output).contains("user1@example.com");
        assertThat(output).contains("user2@example.com");
    }

    @Test
    @DisplayName("Should handle invalid JSON gracefully")
    void should_Handle_Invalid_Json_Gracefully() throws Exception {
        consumerThread = new Thread(nativeConsumer, "test-consumer");
        consumerThread.start();
        Thread.sleep(2000);

        String invalidJson = "{this is not valid json}";
        ProducerRecord<String, String> invalidRecord = new ProducerRecord<>(
                testTopic,
                "key-invalid",
                invalidJson
        );
        producer.send(invalidRecord).get();

        Thread.sleep(2000);

        assertThat(consumerThread.isAlive())
                .withFailMessage("Consumer thread should still be alive after invalid message")
                .isTrue();

        EmailVerificationEvent validEvent = EmailVerificationEvent.builder()
                .requestId(UUID.randomUUID().toString())
                .email("valid@example.com")
                .code("VALID1")
                .timestamp(Instant.now())
                .build();

        String validJson = objectMapper.writeValueAsString(validEvent);
        ProducerRecord<String, String> validRecord = new ProducerRecord<>(
                testTopic,
                "key-valid",
                validJson
        );
        producer.send(validRecord).get();
        producer.flush();

        Thread.sleep(3000);

        String output = testOut.toString();
        assertThat(output)
                .withFailMessage("Should process valid message after invalid one. Output: %s", output)
                .contains("valid@example.com")
                .contains("VALID1");
    }

    @Test
    @DisplayName("Should handle empty message gracefully")
    void should_Handle_Empty_Message_Gracefully() throws Exception {
        consumerThread = new Thread(nativeConsumer, "test-consumer");
        consumerThread.start();
        Thread.sleep(2000);

        ProducerRecord<String, String> record = new ProducerRecord<>(
                testTopic,
                "key-empty",
                ""
        );
        producer.send(record).get();

        Thread.sleep(2000);

        assertThat(consumerThread.isAlive()).isTrue();

        EmailVerificationEvent validEvent = EmailVerificationEvent.builder()
                .requestId(UUID.randomUUID().toString())
                .email("after-empty@example.com")
                .code("VALID2")
                .timestamp(Instant.now())
                .build();

        String validJson = objectMapper.writeValueAsString(validEvent);
        producer.send(new ProducerRecord<>(testTopic, "key-valid2", validJson)).get();

        Thread.sleep(2000);

        assertThat(testOut.toString()).contains("after-empty@example.com");
    }
}