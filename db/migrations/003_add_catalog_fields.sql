-- Existing MySQL installations. Run once before starting the updated server.
ALTER TABLE menu_item
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'ON_SALE',
    ADD COLUMN is_popular BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN display_order BIGINT NOT NULL DEFAULT 0;

ALTER TABLE menu_option
    ADD COLUMN is_required BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN is_multiple BOOLEAN NOT NULL DEFAULT FALSE;
