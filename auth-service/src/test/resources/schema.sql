CREATE TABLE IF NOT EXISTS users (
                                     id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                     email VARCHAR(255) NOT NULL UNIQUE,
                                     verified BOOLEAN NOT NULL DEFAULT FALSE,
                                     verification_code VARCHAR(10),
                                     code_expiry TIMESTAMP,
                                     verified_at TIMESTAMP,
                                     created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                     updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS refresh_tokens (
                                              id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                              token VARCHAR(255) NOT NULL UNIQUE,
                                              user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                              expires_at TIMESTAMP NOT NULL,
                                              revoked BOOLEAN NOT NULL DEFAULT FALSE,
                                              created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                              updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);