CREATE TABLE image_upload_sessions (
    id uuid PRIMARY KEY,
    user_id integer NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    purpose varchar(20) NOT NULL,
    manifest text NOT NULL,
    status varchar(16) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    request_fingerprint varchar(64),
    response_json text
);
CREATE INDEX idx_image_upload_sessions_expiry ON image_upload_sessions(expires_at);
