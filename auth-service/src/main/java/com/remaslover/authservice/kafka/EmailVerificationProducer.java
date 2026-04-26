package com.remaslover.authservice.kafka;

import com.remaslover.authservice.model.event.EmailVerificationEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.concurrent.CompletableFuture;


@Slf4j
@Component
@RequiredArgsConstructor
public class EmailVerificationProducer {

    private static final String TOPIC = "email-verification-request";

    private final KafkaTemplate<String, EmailVerificationEvent> kafkaTemplate;


    public Mono<SendResult<String, EmailVerificationEvent>> send(EmailVerificationEvent event) {
        log.debug("Sending verification event to Kafka: email={}, requestId={}",
                event.getEmail(), event.getRequestId());

        CompletableFuture<SendResult<String, EmailVerificationEvent>> future =
                kafkaTemplate.send(TOPIC, event.getEmail(), event);

        return Mono.fromCompletionStage(future)
                .doOnSuccess(result -> {
                    log.info("Verification event sent successfully: email={}, partition={}, offset={}",
                            event.getEmail(),
                            result.getRecordMetadata().partition(),
                            result.getRecordMetadata().offset());
                })
                .doOnError(error -> {
                    log.error("Failed to send verification event: email={}, error={}",
                            event.getEmail(), error.getMessage());
                });
    }


    public void sendSync(EmailVerificationEvent event) {
        send(event).block();
    }
}
