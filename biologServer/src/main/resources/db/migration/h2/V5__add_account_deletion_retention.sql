ALTER TABLE social_account DROP CONSTRAINT fk_social_account_user;
ALTER TABLE social_account ADD CONSTRAINT fk_social_account_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE social_account_history DROP CONSTRAINT fk_social_account_history_user;
ALTER TABLE social_account_history ADD CONSTRAINT fk_social_account_history_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE observations DROP CONSTRAINT fk_observation_user;
ALTER TABLE observations ADD CONSTRAINT fk_observation_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE observation_photos DROP CONSTRAINT fk_observation_photo_observation;
ALTER TABLE observation_photos ADD CONSTRAINT fk_observation_photo_observation FOREIGN KEY (observation_id) REFERENCES observations (id) ON DELETE CASCADE;
ALTER TABLE observation_candidates DROP CONSTRAINT fk_observation_candidate_observation;
ALTER TABLE observation_candidates ADD CONSTRAINT fk_observation_candidate_observation FOREIGN KEY (observation_id) REFERENCES observations (id) ON DELETE CASCADE;
ALTER TABLE observation_candidate_common_names DROP CONSTRAINT fk_observation_candidate_common_name_candidate;
ALTER TABLE observation_candidate_common_names ADD CONSTRAINT fk_observation_candidate_common_name_candidate FOREIGN KEY (candidate_id) REFERENCES observation_candidates (id) ON DELETE CASCADE;
ALTER TABLE community_identification_opinions DROP CONSTRAINT fk_community_identification_observation;
ALTER TABLE community_identification_opinions ADD CONSTRAINT fk_community_identification_observation FOREIGN KEY (observation_id) REFERENCES observations (id) ON DELETE CASCADE;
ALTER TABLE community_identification_opinions DROP CONSTRAINT fk_community_identification_user;
ALTER TABLE community_identification_opinions ADD CONSTRAINT fk_community_identification_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE user_achievements DROP CONSTRAINT fk_user_achievement_user;
ALTER TABLE user_achievements ADD CONSTRAINT fk_user_achievement_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE user_challenge_activity_receipts DROP CONSTRAINT fk_user_challenge_activity_receipt_user;
ALTER TABLE user_challenge_activity_receipts ADD CONSTRAINT fk_user_challenge_activity_receipt_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE user_challenge_progress DROP CONSTRAINT fk_user_challenge_progress_user;
ALTER TABLE user_challenge_progress ADD CONSTRAINT fk_user_challenge_progress_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE notifications DROP CONSTRAINT fk_notification_recipient;
ALTER TABLE notifications ADD CONSTRAINT fk_notification_recipient FOREIGN KEY (recipient_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE notifications DROP CONSTRAINT fk_notification_actor;
ALTER TABLE notifications ADD CONSTRAINT fk_notification_actor FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE notifications DROP CONSTRAINT fk_notification_observation;
ALTER TABLE notifications ADD CONSTRAINT fk_notification_observation FOREIGN KEY (observation_id) REFERENCES observations (id) ON DELETE CASCADE;
ALTER TABLE push_tokens DROP CONSTRAINT fk_push_token_user;
ALTER TABLE push_tokens ADD CONSTRAINT fk_push_token_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;
ALTER TABLE content_reports ALTER COLUMN reporter_id DROP NOT NULL;
ALTER TABLE content_reports DROP CONSTRAINT fk_content_report_reporter;
ALTER TABLE content_reports ADD CONSTRAINT fk_content_report_reporter FOREIGN KEY (reporter_id) REFERENCES users (id) ON DELETE SET NULL;

ALTER TABLE moderation_cases ADD COLUMN retention_expires_at timestamp(6) with time zone;

CREATE TABLE account_deletion_requests (
    id uuid PRIMARY KEY,
    user_id integer,
    status varchar(16) NOT NULL,
    requested_at timestamp(6) with time zone NOT NULL,
    last_attempt_at timestamp(6) with time zone,
    completed_at timestamp(6) with time zone,
    expires_at timestamp(6) with time zone,
    CONSTRAINT chk_account_deletion_request_status CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED')),
    CONSTRAINT fk_account_deletion_request_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_account_deletion_request_status ON account_deletion_requests (status, last_attempt_at);
CREATE INDEX idx_account_deletion_request_expiry ON account_deletion_requests (expires_at);

COMMENT ON COLUMN observations.latitude IS '사용자가 지도에서 지정한 관찰 대상 장소의 위도';
COMMENT ON COLUMN observations.longitude IS '사용자가 지도에서 지정한 관찰 대상 장소의 경도';
