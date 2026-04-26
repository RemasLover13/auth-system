CREATE TABLE users
(
    id                UUID PRIMARY KEY      DEFAULT gen_random_uuid(),
    email             VARCHAR(255) NOT NULL UNIQUE,
    verified          BOOLEAN      NOT NULL DEFAULT FALSE,
    verification_code VARCHAR(6),
    code_expiry       TIMESTAMP,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    verified_at       TIMESTAMP
);

CREATE UNIQUE INDEX idx_email ON users (email);
CREATE INDEX idx_verification_code ON users (verification_code);