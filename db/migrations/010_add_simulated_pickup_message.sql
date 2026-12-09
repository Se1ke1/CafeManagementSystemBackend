CREATE TABLE IF NOT EXISTS simulated_pickup_message (
    order_id BINARY(16) NOT NULL,
    channel VARCHAR(16) NOT NULL,
    phone_number VARCHAR(16) NOT NULL,
    message VARCHAR(160) NOT NULL,
    accepted_at DATETIME(3) NOT NULL,
    PRIMARY KEY (order_id),
    CONSTRAINT ck_pickup_message_channel CHECK (channel IN ('SMS', 'KAKAO_ALIMTALK'))
) ENGINE=InnoDB;
