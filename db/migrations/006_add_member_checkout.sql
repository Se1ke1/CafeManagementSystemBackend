-- Legacy orders keep their original kitchen data. Each ALTER adds its snapshot columns atomically.
SET @add_line_snapshot = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'order_item' AND column_name = 'line_position'
), 'SELECT 1',
    'ALTER TABLE order_item ADD COLUMN menu_name VARCHAR(100) NULL, ADD COLUMN line_position INT NULL, ADD COLUMN unit_base_amount BIGINT NULL, ADD COLUMN unit_sell_amount BIGINT NULL');
PREPARE add_line_snapshot FROM @add_line_snapshot;
EXECUTE add_line_snapshot;
DEALLOCATE PREPARE add_line_snapshot;

SET @add_option_snapshot = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'order_option_item' AND column_name = 'option_position'
), 'SELECT 1',
    'ALTER TABLE order_option_item ADD COLUMN option_position INT NULL, ADD COLUMN group_id BINARY(16) NULL, ADD COLUMN group_name VARCHAR(100) NULL, ADD COLUMN option_item_name VARCHAR(100) NULL');
PREPARE add_option_snapshot FROM @add_option_snapshot;
EXECUTE add_option_snapshot;
DEALLOCATE PREPARE add_option_snapshot;

CREATE TABLE IF NOT EXISTS checkout_attempt (
    id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    request_key BINARY(16) NOT NULL,
    digest VARCHAR(64) NOT NULL,
    order_id BINARY(16) NULL,
    paid_quote_id BINARY(16) NULL,
    receipt_id BINARY(16) NULL,
    order_type VARCHAR(16) NULL,
    payment_method VARCHAR(16) NULL,
    payment_provider VARCHAR(16) NULL,
    notification_channel VARCHAR(16) NULL,
    phone_number VARCHAR(16) NULL,
    paid_at DATETIME(3) NULL,
    refunded_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_checkout_owner_key UNIQUE (user_id, request_key),
    CONSTRAINT uk_checkout_order UNIQUE (order_id),
    CONSTRAINT uk_checkout_paid_quote UNIQUE (paid_quote_id),
    CONSTRAINT uk_checkout_receipt UNIQUE (receipt_id),
    CONSTRAINT fk_checkout_user FOREIGN KEY (user_id) REFERENCES `user` (id),
    CONSTRAINT fk_checkout_order FOREIGN KEY (order_id) REFERENCES `order` (id)
) ENGINE=InnoDB;
