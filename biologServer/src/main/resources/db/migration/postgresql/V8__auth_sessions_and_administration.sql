ALTER TABLE users ADD COLUMN blocked boolean NOT NULL DEFAULT false;
CREATE TABLE auth_sessions (
    id uuid PRIMARY KEY, kind varchar(16) NOT NULL, subject_id varchar(64) NOT NULL,
    credential_version integer NOT NULL, expires_at timestamp(6) with time zone NOT NULL,
    revoked boolean NOT NULL DEFAULT false
);
CREATE INDEX idx_auth_session_subject ON auth_sessions(kind, subject_id);
CREATE INDEX idx_auth_session_expiry ON auth_sessions(expires_at);
CREATE TABLE auth_refresh_tokens (
    token_hash varchar(64) PRIMARY KEY, session_id uuid NOT NULL REFERENCES auth_sessions(id) ON DELETE CASCADE,
    used boolean NOT NULL DEFAULT false
);
CREATE INDEX idx_refresh_session ON auth_refresh_tokens(session_id);
CREATE TABLE admin_accounts (
    id uuid PRIMARY KEY, email varchar(254) NOT NULL UNIQUE, password_hash varchar(100) NOT NULL,
    enabled boolean NOT NULL DEFAULT true
);
CREATE TABLE user_sanctions (
    id uuid PRIMARY KEY, target_user_id integer, actor varchar(64) NOT NULL,
    action varchar(32) NOT NULL, reason varchar(500), deletion_request_id uuid, created_at timestamp(6) with time zone NOT NULL,
    retention_expires_at timestamp(6) with time zone
);
CREATE INDEX idx_sanction_target ON user_sanctions(target_user_id, created_at);
ALTER TABLE moderation_actions ALTER COLUMN actor TYPE varchar(64);

ALTER TABLE users ADD COLUMN row_version bigint NOT NULL DEFAULT 0;
ALTER TABLE moderation_cases ADD COLUMN row_version bigint NOT NULL DEFAULT 0;
