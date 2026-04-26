package com.remaslover.module;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.remaslover.config.KafkaConfig;
import com.remaslover.consumer.NativeKafkaConsumer;
import com.remaslover.model.EmailVerificationEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

import org.junit.jupiter.api.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("NativeKafkaConsumer Unit Tests")
class NativeKafkaConsumerTest {

    @Mock
    private KafkaConfig kafkaConfig;

    @Mock
    private KafkaConsumer<String, String> kafkaConsumer;

    private NativeKafkaConsumer nativeConsumer;
    private MockedConstruction<KafkaConsumer> mockedConstruction;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    private final PrintStream originalOut = System.out;
    private ByteArrayOutputStream testOut;

    @BeforeEach
    void setUp() {
        testOut = new ByteArrayOutputStream();
        System.setOut(new PrintStream(testOut));

        when(kafkaConfig.getTopic()).thenReturn("email-verification");
        when(kafkaConfig.getPollTimeoutMs()).thenReturn(100L);

        Properties props = new Properties();
        props.put("bootstrap.servers", "localhost:9092");
        props.put("group.id", "test-group");
        props.put("key.deserializer",
                "org.apache.kafka.common.serialization.StringDeserializer");
        props.put("value.deserializer",
                "org.apache.kafka.common.serialization.StringDeserializer");
        props.put("auto.offset.reset", "earliest");
        props.put("enable.auto.commit", "true");

        when(kafkaConfig.getConsumerProperties()).thenReturn(props);

        mockedConstruction = mockConstruction(KafkaConsumer.class,
                (mock, context) -> {
                    when(mock.poll(any(Duration.class)))
                            .thenReturn(ConsumerRecords.empty());
                });

        nativeConsumer = new NativeKafkaConsumer(kafkaConfig);

        if (!mockedConstruction.constructed().isEmpty()) {
            kafkaConsumer = mockedConstruction.constructed().get(0);
        }
    }

    @AfterEach
    void tearDown() {
        System.setOut(originalOut);
        if (nativeConsumer != null) {
            nativeConsumer.shutdown();
        }
        if (mockedConstruction != null) {
            mockedConstruction.close();
        }
    }

    @Nested
    @DisplayName("processRecord()")
    class ProcessRecordTests {

        @Test
        @DisplayName("Should process valid event successfully")
        void shouldProcessValidEvent() throws JsonProcessingException, InterruptedException {
            EmailVerificationEvent event = createValidEvent();
            String jsonValue = objectMapper.writeValueAsString(event);

            ConsumerRecord<String, String> record = new ConsumerRecord<>(
                    "email-verification", 0, 0L, "key", jsonValue
            );

            ConsumerRecords<String, String> records = new ConsumerRecords<>(
                    Map.of(new TopicPartition("email-verification", 0), List.of(record))
            );

            when(kafkaConsumer.poll(any(Duration.class)))
                    .thenReturn(records)
                    .thenReturn(ConsumerRecords.empty());

            Thread consumerThread = new Thread(nativeConsumer, "test-consumer");
            consumerThread.start();

            Thread.sleep(1000);

            nativeConsumer.shutdown();
            consumerThread.join(2000);

            String output = testOut.toString();
            assertThat(output)
                    .contains(event.getEmail())
                    .contains(event.getCode())
                    .contains("NEW EMAIL VERIFICATION REQUEST");

            verify(kafkaConsumer).subscribe(Collections.singletonList("email-verification"));
        }

        @Test
        @DisplayName("Should handle invalid JSON gracefully")
        void shouldHandleInvalidJson() {
            String invalidJson = "{invalid json}";
            ConsumerRecord<String, String> record = new ConsumerRecord<>(
                    "email-verification", 0, 0L, "key", invalidJson
            );

            TestableConsumer testConsumer = new TestableConsumer(kafkaConfig);

            testConsumer.testProcessRecord(record);

            String output = testOut.toString();
            assertThat(output).doesNotContain("NEW EMAIL VERIFICATION REQUEST");
        }

        @Test
        @DisplayName("Should handle empty JSON gracefully")
        void shouldHandleEmptyJson() {
            String emptyJson = "";
            ConsumerRecord<String, String> record = new ConsumerRecord<>(
                    "email-verification", 0, 0L, "key", emptyJson
            );

            TestableConsumer testConsumer = new TestableConsumer(kafkaConfig);

            testConsumer.testProcessRecord(record);

            String output = testOut.toString();
            assertThat(output).doesNotContain("NEW EMAIL VERIFICATION REQUEST");
        }
    }

    @Nested
    @DisplayName("shutdown()")
    class ShutdownTests {

        @Test
        @DisplayName("Should stop running flag")
        void shouldStopRunningFlag() {
            assertThat(nativeConsumer.isRunning()).isTrue();

            nativeConsumer.shutdown();

            assertThat(nativeConsumer.isRunning()).isFalse();
        }
    }

    private static class TestableConsumer extends NativeKafkaConsumer {

        public TestableConsumer(KafkaConfig config) {
            super(config);
        }

        public void testProcessRecord(ConsumerRecord<String, String> record) {
            super.processRecord(record);
        }
    }

    private EmailVerificationEvent createValidEvent() {
        return EmailVerificationEvent.builder()
                .requestId(UUID.randomUUID().toString())
                .email("test@example.com")
                .code("123456")
                .timestamp(Instant.now())
                .build();
    }
}