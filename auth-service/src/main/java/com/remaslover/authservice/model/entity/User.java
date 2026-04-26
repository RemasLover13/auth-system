package com.remaslover.authservice.model.entity;

import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@Table("users")
public class User {
    @Id
    private UUID id;

    private String email;
    private boolean verified;

    @Column("verification_code")
    private String verificationCode;

    @Column("code_expiry")
    private LocalDateTime codeExpiry;

    @Column("verified_at")
    private LocalDateTime verifiedAt;

    @CreatedDate
    @Column("created_at")
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column("updated_at")
    private LocalDateTime updatedAt;

    @Builder
    public User(UUID id, String email, boolean verified,
                String verificationCode, LocalDateTime codeExpiry,
                LocalDateTime verifiedAt) {
        this.id = id;
        this.email = email;
        this.verified = verified;
        this.verificationCode = verificationCode;
        this.codeExpiry = codeExpiry;
        this.verifiedAt = verifiedAt;
    }


    public boolean isCodeExpired() {
        return codeExpiry == null || LocalDateTime.now().isAfter(codeExpiry);
    }

    public boolean isReadyForVerification() {
        return !verified && verificationCode != null && !isCodeExpired();
    }
}