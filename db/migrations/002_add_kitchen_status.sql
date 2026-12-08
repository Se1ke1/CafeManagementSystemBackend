ALTER TABLE `order`
    ADD COLUMN kitchen_status VARCHAR(16) NOT NULL DEFAULT 'RECEIVED',
    ADD COLUMN kitchen_version BIGINT NOT NULL DEFAULT 1,
    ADD COLUMN cancel_reason VARCHAR(200) NULL,
    ADD INDEX ix_order_kitchen_board (state, kitchen_status, created_at, id);
