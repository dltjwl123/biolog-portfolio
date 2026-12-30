ALTER TABLE user_term_acceptances DROP CONSTRAINT chk_user_term_registration_source;
ALTER TABLE user_term_acceptances ADD CONSTRAINT chk_user_term_registration_source
    CHECK (registration_source IN ('EMAIL', 'GOOGLE', 'APPLE', 'KAKAO', 'NAVER'));

CREATE TABLE apple_login_challenge (
    nonce varchar(36) PRIMARY KEY,
    expires_at timestamp(6) with time zone NOT NULL
);
CREATE INDEX idx_apple_login_challenge_expiry ON apple_login_challenge (expires_at);
