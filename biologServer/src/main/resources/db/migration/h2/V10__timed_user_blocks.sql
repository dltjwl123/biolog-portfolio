ALTER TABLE users ADD COLUMN blocked_until timestamp(6) with time zone;
ALTER TABLE user_sanctions ADD COLUMN blocked_until timestamp(6) with time zone;
