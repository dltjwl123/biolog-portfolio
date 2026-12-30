CREATE TABLE apple_authorization (
    subject varchar(255) PRIMARY KEY,
    encrypted_refresh_token text,
    user_id integer UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    expires_at timestamp(6) with time zone,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT chk_apple_authorization_owner CHECK (user_id IS NOT NULL OR expires_at IS NOT NULL)
);
CREATE INDEX idx_apple_authorization_expiry ON apple_authorization (expires_at);
