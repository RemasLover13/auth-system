package com.remaslover.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class EmailVerificationEvent {

    private String email;
    private String code;

    @Builder.Default
    private String requestId = UUID.randomUUID().toString();

    @Builder.Default
    private Instant timestamp = Instant.now();


    public static EmailVerificationEvent of(String email, String code) {
        return EmailVerificationEvent.builder()
                .email(email)
                .code(code)
                .build();
    }
}