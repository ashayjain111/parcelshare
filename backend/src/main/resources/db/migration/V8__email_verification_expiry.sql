ALTER TABLE users ADD COLUMN verify_expires_at TIMESTAMP;

-- Previous signups could be marked verified while still holding an unused link.
UPDATE users SET email_verified = FALSE, verify_token = NULL WHERE verify_token IS NOT NULL;
