CREATE TABLE notifications (
    id uuid PRIMARY KEY,
    recipient_id integer NOT NULL,
    actor_id integer NOT NULL,
    observation_id uuid NOT NULL,
    identification_opinion_id uuid NOT NULL,
    opinion_species_name varchar(255) NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    read_at timestamp(6) with time zone,
    CONSTRAINT uk_notification_identification_opinion
        UNIQUE (identification_opinion_id),
    CONSTRAINT fk_notification_recipient
        FOREIGN KEY (recipient_id) REFERENCES users (id),
    CONSTRAINT fk_notification_actor
        FOREIGN KEY (actor_id) REFERENCES users (id),
    CONSTRAINT fk_notification_observation
        FOREIGN KEY (observation_id) REFERENCES observations (id)
);

CREATE INDEX idx_notification_recipient_created
    ON notifications (recipient_id, created_at, id);

CREATE TABLE push_tokens (
    id uuid PRIMARY KEY,
    user_id integer NOT NULL,
    expo_push_token varchar(255) NOT NULL,
    platform varchar(16) NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT uk_push_token_expo_push_token UNIQUE (expo_push_token),
    CONSTRAINT chk_push_token_platform CHECK (platform IN ('ANDROID', 'IOS')),
    CONSTRAINT fk_push_token_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE INDEX idx_push_token_user ON push_tokens (user_id);

CREATE TABLE push_receipt_checks (
    id uuid PRIMARY KEY,
    notification_id uuid NOT NULL,
    push_token_id uuid NOT NULL,
    expo_push_token varchar(255) NOT NULL,
    expo_ticket_id varchar(255) NOT NULL,
    sent_at timestamp(6) with time zone NOT NULL,
    next_check_at timestamp(6) with time zone NOT NULL,
    attempt_count integer DEFAULT 0 NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT uk_push_receipt_check_ticket UNIQUE (expo_ticket_id)
);

CREATE INDEX idx_push_receipt_check_next
    ON push_receipt_checks (next_check_at);
