-- Idempotent schema for a fresh database and for Supabase tables created by
-- older versions. CREATE TABLE IF NOT EXISTS never adds columns to an existing
-- table, so every later column is repeated as an ALTER TABLE ... IF NOT EXISTS.
CREATE TABLE IF NOT EXISTS game (
    id VARCHAR(255) PRIMARY KEY,
    name VARCHAR(255),
    max_price DECIMAL(19, 2),
    exchange_date DATE,
    assignments_done BOOLEAN DEFAULT false,
    admin_password_hash VARCHAR(255),
    owner_email VARCHAR(255),
    password_reset_token_hash VARCHAR(64),
    password_reset_expires_at TIMESTAMP,
    password_reset_sent_at TIMESTAMP
);

ALTER TABLE game ADD COLUMN IF NOT EXISTS admin_password_hash VARCHAR(255);
-- The owner address is used only to recover the organizer password. Legacy
-- games keep it null and cannot use the recovery flow.
ALTER TABLE game ADD COLUMN IF NOT EXISTS owner_email VARCHAR(255);
-- Only the SHA-256 hash of the reset token is stored, never the token itself.
ALTER TABLE game ADD COLUMN IF NOT EXISTS password_reset_token_hash VARCHAR(64);
ALTER TABLE game ADD COLUMN IF NOT EXISTS password_reset_expires_at TIMESTAMP;
ALTER TABLE game ADD COLUMN IF NOT EXISTS password_reset_sent_at TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_game_password_reset_token
    ON game(password_reset_token_hash);

CREATE TABLE IF NOT EXISTS participant (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255),
    email VARCHAR(255),
    wish_list TEXT,
    assigned_to_email VARCHAR(255),
    email_sent BOOLEAN DEFAULT false,
    confirmed BOOLEAN DEFAULT true,
    confirmation_token VARCHAR(64),
    confirmation_sent_at TIMESTAMP,
    confirmation_token_expires_at TIMESTAMP,
    preferred_language VARCHAR(8),
    game_id VARCHAR(255),
    CONSTRAINT fk_game FOREIGN KEY (game_id) REFERENCES game(id) ON DELETE CASCADE
);

-- Existing rows predate double opt-in, so they stay confirmed. New joins set
-- the flag to false explicitly from the application.
ALTER TABLE participant ADD COLUMN IF NOT EXISTS confirmed BOOLEAN DEFAULT true;
ALTER TABLE participant ADD COLUMN IF NOT EXISTS confirmation_token VARCHAR(64);
ALTER TABLE participant ADD COLUMN IF NOT EXISTS confirmation_sent_at TIMESTAMP;
ALTER TABLE participant ADD COLUMN IF NOT EXISTS confirmation_token_expires_at TIMESTAMP;
-- Language chosen at join time. Null for legacy rows, which fall back to Spanish.
ALTER TABLE participant ADD COLUMN IF NOT EXISTS preferred_language VARCHAR(8);

CREATE INDEX IF NOT EXISTS idx_participant_game ON participant(game_id);
CREATE INDEX IF NOT EXISTS idx_participant_email ON participant(email);
CREATE INDEX IF NOT EXISTS idx_participant_confirmation_token ON participant(confirmation_token);

-- One row per address and game. Emails are normalized to lowercase before
-- insertion, so the plain columns are enough. This also closes the race where
-- two simultaneous joins both pass the service-level duplicate check.
CREATE UNIQUE INDEX IF NOT EXISTS ux_participant_game_email
    ON participant(game_id, email);
