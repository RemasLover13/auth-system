package com.remaslover.authservice.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {
    @Value("${kafka.topics.email-verification.name:email-verification-request}")
    private String emailVerificationTopic;

    @Value("${kafka.topics.email-verification.partitions:3}")
    private int partitions;

    @Value("${kafka.topics.email-verification.replicas:1}")
    private int replicas;

    @Bean
    public NewTopic emailVerificationTopic() {
        return TopicBuilder.name(emailVerificationTopic)
                .partitions(partitions)
                .replicas(replicas)
                .config("retention.ms", "604800000")
                .config("cleanup.policy", "delete")
                .config("compression.type", "snappy")
                .build();
    }

    @Bean
    public NewTopic emailVerificationDLT() {
        return TopicBuilder.name(emailVerificationTopic + ".DLT")
                .partitions(partitions)
                .replicas(replicas)
                .config("retention.ms", "2592000000")
                .config("cleanup.policy", "delete")
                .config("max.message.bytes", "1048576")
                .build();
    }

    @Bean
    public NewTopic emailVerificationRetry() {
        return TopicBuilder.name(emailVerificationTopic + ".RETRY")
                .partitions(partitions)
                .replicas(replicas)
                .config("retention.ms", "86400000")
                .config("cleanup.policy", "delete")
                .build();
    }
}