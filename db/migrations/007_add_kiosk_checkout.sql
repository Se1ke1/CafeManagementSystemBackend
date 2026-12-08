-- A checkout belongs to either a customer account or a single anonymous kiosk visit.
-- Existing member orders retain user_id. This ALTER is one atomic MySQL 8 DDL operation.
SET @add_kiosk_checkout = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'checkout_attempt' AND column_name = 'kiosk_session_id'
), 'SELECT 1',
    'ALTER TABLE checkout_attempt
       MODIFY COLUMN user_id BINARY(16) NULL,
       ADD COLUMN kiosk_session_id BINARY(16) NULL,
       ADD CONSTRAINT uk_checkout_kiosk_key UNIQUE (kiosk_session_id, request_key),
       ADD CONSTRAINT ck_checkout_owner CHECK ((user_id IS NULL) <> (kiosk_session_id IS NULL))');
PREPARE add_kiosk_checkout FROM @add_kiosk_checkout;
EXECUTE add_kiosk_checkout;
DEALLOCATE PREPARE add_kiosk_checkout;
