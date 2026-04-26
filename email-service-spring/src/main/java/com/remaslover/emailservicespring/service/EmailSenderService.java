package com.remaslover.emailservicespring.service;

import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import reactor.core.publisher.Mono;

public interface EmailSenderService {
    Mono<Void> sendVerificationEmail(EmailVerificationEvent event);
    Mono<Boolean> isEmailServiceAvailable();
}