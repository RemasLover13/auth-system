package com.remaslover.authservice.it.config;

import com.remaslover.authservice.model.event.EmailVerificationEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class KafkaTestConsumer {

    Logger log = LoggerFactory.getLogger(KafkaTestConsumer.class);


    private final List<EmailVerificationEvent> receivedEvents = new CopyOnWriteArrayList<>();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @KafkaListener(topics = "email-verification-request", groupId = "test-group")
    public void listen(ConsumerRecord<String, String> record) {
        try {
            EmailVerificationEvent event = objectMapper.readValue(
                    record.value(),
                    EmailVerificationEvent.class
            );
            log.info("Test consumer received event: email={}, code={}",
                    event.getEmail(), event.getCode());
            receivedEvents.add(event);
        } catch (Exception e) {
            log.error("Failed to deserialize event: {}", e.getMessage(), e);
        }
    }

    public List<EmailVerificationEvent> getReceivedEvents() {
        return receivedEvents;
    }

    public void clear() {
        receivedEvents.clear();
    }
}