package com.remaslover.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.remaslover.config.KafkaConfig;
import com.remaslover.model.EmailVerificationEvent;
import com.remaslover.service.EmailPrinter;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Collections;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

public class NativeKafkaConsumer implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(NativeKafkaConsumer.class);

    private final KafkaConsumer<String, String> consumer;
    private final KafkaConfig config;
    private final EmailPrinter emailPrinter;
    private final ObjectMapper objectMapper;
    private final AtomicBoolean running = new AtomicBoolean(true);

    public NativeKafkaConsumer(KafkaConfig config) {
        this.config = config;
        this.emailPrinter = new EmailPrinter();
        this.objectMapper = configureObjectMapper();
        this.consumer = createConsumer(config.getConsumerProperties());
    }

    KafkaConsumer<String, String> createConsumer(Properties props) {
        return new KafkaConsumer<>(props);
    }

    private ObjectMapper configureObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return mapper;
    }

    @Override
    public void run() {
        try {
            log.info("Starting Kafka consumer...");

            consumer.subscribe(Collections.singletonList(config.getTopic()));
            log.info("Subscribed to topic: {}", config.getTopic());

            while (running.get()) {
                try {
                    ConsumerRecords<String, String> records =
                            consumer.poll(Duration.ofMillis(config.getPollTimeoutMs()));

                    if (records.isEmpty()) {
                        continue;
                    }

                    log.debug("Received {} records", records.count());

                    for (ConsumerRecord<String, String> record : records) {
                        processRecord(record);
                    }

                    consumer.commitSync();
                    log.debug("Offsets committed");

                } catch (Exception e) {
                    log.error("Error in consumer poll loop: {}", e.getMessage(), e);

                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }

        } catch (Exception e) {
            log.error("Fatal error in Kafka consumer", e);
        } finally {
            shutdown();
        }
    }

    protected void processRecord(ConsumerRecord<String, String> record) {
        log.info("Received message - Topic: {}, Partition: {}, Offset: {}, Key: {}",
                record.topic(), record.partition(), record.offset(), record.key());

        try {
            EmailVerificationEvent event = deserializeEvent(record.value());

            if (event != null) {
                emailPrinter.printEmail(event);

                log.info(" Successfully processed event for: {}", event.getEmail());
            } else {
                log.warn("️ Invalid event received: {}", record.value());
            }

        } catch (Exception e) {
            log.error(" Failed to process record from offset {}: {}",
                    record.offset(), e.getMessage());

            handleDeserializationError(record);
        }
    }

    private EmailVerificationEvent deserializeEvent(String jsonValue) {
        try {
            if (jsonValue == null || jsonValue.isBlank()) {
                log.warn("Empty or null message value");
                return null;
            }

            return objectMapper.readValue(jsonValue, EmailVerificationEvent.class);

        } catch (JsonProcessingException e) {
            log.error("JSON deserialization failed: {}", e.getMessage());
            log.debug("Raw JSON: {}", jsonValue);
            return null;
        }
    }

    private void handleDeserializationError(ConsumerRecord<String, String> record) {
        log.error("Skipping corrupted message at offset {}", record.offset());
    }

    public void shutdown() {
        log.info("Shutting down Kafka consumer...");
        running.set(false);

        try {
            if (consumer != null) {
                consumer.wakeup();

                consumer.close(Duration.ofSeconds(10));
                log.info("Kafka consumer closed successfully");
            }
        } catch (Exception e) {
            log.error("Error closing Kafka consumer: {}", e.getMessage());
        }
    }

    public boolean isRunning() {
        return running.get();
    }
}
