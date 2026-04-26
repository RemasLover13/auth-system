package com.remaslover.config;

import lombok.Getter;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.Properties;

public class KafkaConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConfig.class);
    private static final String PROPERTIES_FILE = "application.properties";

    private final Properties properties;
    @Getter
    private final String topic;
    @Getter
    private final long pollTimeoutMs;

    public KafkaConfig() {
        this.properties = loadProperties();
        this.topic = properties.getProperty("kafka.topic", "email-verification-request");
        this.pollTimeoutMs = Long.parseLong(properties.getProperty("kafka.poll-timeout-ms", "10000"));
    }

    private Properties loadProperties() {
        Properties properties = new Properties();

        try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream(PROPERTIES_FILE)) {
            if (inputStream != null) {
                properties.load(inputStream);
                log.info("load properties successful");
            } else {
                log.warn("load properties failed");
            }
        } catch (Exception e) {
            log.error("load properties failed", e);
        }
        return properties;
    }

    public Properties getConsumerProperties() {
        Properties consumerProps = new Properties();

        consumerProps.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                properties.getProperty("kafka.bootstrap.servers", "localhost:9092"));

        consumerProps.put(ConsumerConfig.GROUP_ID_CONFIG,
                properties.getProperty("kafka.group.id", "email-service-group"));

        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                properties.getProperty("kafka.auto.offset.reset", "earliest"));

        consumerProps.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,
                properties.getProperty("kafka.enable.auto.commit", "false"));

        consumerProps.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG,
                properties.getProperty("kafka.max.poll.records", "10"));

        consumerProps.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                org.apache.kafka.common.serialization.StringDeserializer.class.getName());

        consumerProps.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                org.apache.kafka.common.serialization.StringDeserializer.class.getName());

        consumerProps.put(ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG, "30000");
        consumerProps.put(ConsumerConfig.HEARTBEAT_INTERVAL_MS_CONFIG, "10000");
        consumerProps.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, "300000");
        consumerProps.put(ConsumerConfig.MAX_PARTITION_FETCH_BYTES_CONFIG, "1048576");

        log.info("Kafka consumer configured: bootstrap={}, topic={}, group={}",
                consumerProps.get(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG),
                topic,
                consumerProps.get(ConsumerConfig.GROUP_ID_CONFIG));

        return consumerProps;
    }

    public int getShutdownTimeoutSeconds() {
        return Integer.parseInt(
                properties.getProperty("app.shutdown.timeout.seconds", "30")
        );
    }
}
