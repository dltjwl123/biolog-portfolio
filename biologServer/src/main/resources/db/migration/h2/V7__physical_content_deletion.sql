ALTER TABLE notifications ALTER COLUMN actor_id DROP NOT NULL;
ALTER TABLE notifications ALTER COLUMN observation_id DROP NOT NULL;
ALTER TABLE notifications ALTER COLUMN identification_opinion_id DROP NOT NULL;
ALTER TABLE notifications DROP CONSTRAINT fk_notification_actor;
ALTER TABLE notifications ADD CONSTRAINT fk_notification_actor FOREIGN KEY (actor_id) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE notifications DROP CONSTRAINT fk_notification_observation;
ALTER TABLE notifications ADD CONSTRAINT fk_notification_observation FOREIGN KEY (observation_id) REFERENCES observations(id) ON DELETE SET NULL;
UPDATE notifications SET identification_opinion_id = NULL WHERE identification_opinion_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM community_identification_opinions o WHERE o.id = notifications.identification_opinion_id);
ALTER TABLE notifications ADD CONSTRAINT fk_notification_opinion FOREIGN KEY (identification_opinion_id) REFERENCES community_identification_opinions(id) ON DELETE SET NULL;
CREATE TABLE content_deletion_requests (
    id uuid PRIMARY KEY, observation_id uuid NOT NULL UNIQUE, owner_id integer NOT NULL,
    object_prefix varchar(1024) NOT NULL, status varchar(16) NOT NULL,
    attempt_count integer DEFAULT 0 NOT NULL,
    requested_at timestamp(6) with time zone NOT NULL,
    last_attempt_at timestamp(6) with time zone, attempt_token uuid
);
CREATE INDEX idx_content_deletion_status ON content_deletion_requests(status, last_attempt_at);

ALTER TABLE account_deletion_requests ADD COLUMN attempt_count integer NOT NULL DEFAULT 0;
