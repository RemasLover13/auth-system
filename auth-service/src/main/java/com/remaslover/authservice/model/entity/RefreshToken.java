package com.remaslover.authservice.model.entity;

import lombok.AllArgsConstructor;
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
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Table("refresh_tokens")
public class RefreshToken {

    @Id
    @Column("id")
    private UUID id;

    @CreatedDate
    @Column("created_at")
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column("updated_at")
    private LocalDateTime updatedAt;

    private String token;

    @Column("user_id")
    private UUID userId;

    @Column("expires_at")
    private LocalDateTime expiresAt;

    private boolean revoked;

    public void generateIdIfNeeded() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }


    public boolean isValid() {
        return !revoked
                && expiresAt != null
                && LocalDateTime.now().isBefore(expiresAt);
    }
}
