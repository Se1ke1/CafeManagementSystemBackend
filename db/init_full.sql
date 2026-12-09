DROP TABLE IF EXISTS `simulated_pickup_message`;
DROP TABLE IF EXISTS `checkout_attempt`;
DROP TABLE IF EXISTS `catalog_image_lifecycle`;
DROP TABLE IF EXISTS `member_cart_option`;
DROP TABLE IF EXISTS `member_cart_line`;
DROP TABLE IF EXISTS `member_cart`;
DROP TABLE IF EXISTS `order_option_item`;
DROP TABLE IF EXISTS `order_item`;
DROP TABLE IF EXISTS `order`;
DROP TABLE IF EXISTS `menu_option_item`;
DROP TABLE IF EXISTS `menu_option`;
DROP TABLE IF EXISTS `menu_item`;
DROP TABLE IF EXISTS `category`;
DROP TABLE IF EXISTS `user`;
DROP TABLE IF EXISTS `users`;
CREATE TABLE IF NOT EXISTS catalog_image_lifecycle (
    storage_id VARCHAR(384) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    unreferenced_since_ms BIGINT NULL,
    retiring BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (storage_id)
);

CREATE TABLE IF NOT EXISTS `category` (
    `id` BINARY(16) NOT NULL COMMENT 'UUID PK',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    `state` BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',
    `category_name` VARCHAR(100) NOT NULL COMMENT '카테고리명',
    `upper_category` BINARY(16) NULL COMMENT '상위 카테고리',
    PRIMARY KEY (`id`),
    CONSTRAINT `fk_category_upper_category` FOREIGN KEY (`upper_category`) REFERENCES `category`(`id`)
) COMMENT '카테고리';



CREATE TABLE IF NOT EXISTS `menu_item` (
	id BINARY(16) NOT NULL COMMENT 'UUID PK',
	created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',
    name VARCHAR(255) NOT NULL COMMENT '메뉴명',
    description VARCHAR(255) NULL COMMENT '설명',
    image_url VARCHAR(255) NULL COMMENT '이미지 URL',
    base_price BIGINT NOT NULL DEFAULT 0 COMMENT '정가',
    sell_price BIGINT NOT NULL DEFAULT 0 COMMENT '판매가',
    status VARCHAR(16) NOT NULL DEFAULT 'ON_SALE',
    is_popular BOOLEAN NOT NULL DEFAULT FALSE,
    display_order BIGINT NOT NULL DEFAULT 0,
    category_id BINARY(16) NOT NULL COMMENT '카테고리',
    PRIMARY KEY(`id`),
    CONSTRAINT fk_menu_item_category FOREIGN KEY (`category_id`) REFERENCES category(`id`)
) COMMENT '메뉴 항목';

CREATE TABLE IF NOT EXISTS `menu_option` (
    id BINARY(16) NOT NULL COMMENT 'UUID PK',
	created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',
    menu_item_id BINARY(16) NOT NULL COMMENT '메뉴 항목 ID',
	option_name VARCHAR(255) NOT NULL COMMENT '옵션명',
	option_description VARCHAR(255) NULL COMMENT '옵션 설명',
    option_image_url VARCHAR(255) NULL COMMENT '옵션 이미지 URL',
    is_required BOOLEAN NOT NULL DEFAULT FALSE,
    is_multiple BOOLEAN NOT NULL DEFAULT FALSE,
    display_order INT NOT NULL DEFAULT 0,
    PRIMARY KEY(`id`),
    CONSTRAINT fk_menu_option_menu_item FOREIGN KEY (`menu_item_id`) REFERENCES menu_item(`id`)
) COMMENT '메뉴 옵션 그룹';

CREATE TABLE IF NOT EXISTS `menu_option_item` (
	id BINARY(16) NOT NULL COMMENT 'UUID PK',
	created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',
    menu_option_id BINARY(16) NOT NULL COMMENT '메뉴 옵션 그룹 ID',
	item_name VARCHAR(255) NOT NULL COMMENT '선택지 이름',
    item_description VARCHAR(255) NULL COMMENT '선택지 설명',
    item_image_url VARCHAR(255) NULL COMMENT '선택지 이미지 URL',
    display_order INT NOT NULL DEFAULT 0,
    base_price BIGINT NOT NULL DEFAULT 0 COMMENT '정가(변동치)',
    sell_price BIGINT NOT NULL DEFAULT 0 COMMENT '판매가(변동치)',
    PRIMARY KEY(`id`),
    CONSTRAINT fk_menu_option_item_group FOREIGN KEY (`menu_option_id`) REFERENCES menu_option(`id`)
) COMMENT '메뉴 옵션 선택지';

CREATE TABLE IF NOT EXISTS `user` (
	id BINARY(16) NOT NULL COMMENT 'UUID PK',
	created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',
    
    username VARCHAR(255) NOT NULL COMMENT '로그인 ID',
    active_username VARCHAR(255) NULL COMMENT '실제 사용 중인 ID 목록 조회용',
    password VARCHAR(255) NOT NULL COMMENT '비밀번호(해시)',
    name VARCHAR(255) NOT NULL COMMENT '사용자명',
    role ENUM('ADMIN', 'EMPLOYEE', 'USER', 'GUEST') NOT NULL COMMENT '사용자 구분',
    
    PRIMARY KEY (`id`)
) COMMENT '사용자';

CREATE TABLE IF NOT EXISTS `member_cart` (
    user_id BINARY(16) NOT NULL,
    cart_version BIGINT NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_member_cart_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS `member_cart_line` (
    id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    line_position INT NOT NULL,
    menu_id BINARY(16) NOT NULL,
    quantity INT NOT NULL,
    last_selection_label LONGTEXT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_member_cart_line_position UNIQUE (user_id, line_position),
    CONSTRAINT ck_member_cart_line_quantity CHECK (quantity BETWEEN 1 AND 99),
    CONSTRAINT fk_member_cart_line_cart FOREIGN KEY (user_id) REFERENCES member_cart (user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS `member_cart_option` (
    line_id BINARY(16) NOT NULL,
    option_position INT NOT NULL,
    option_item_id BINARY(16) NOT NULL,
    PRIMARY KEY (line_id, option_position),
    CONSTRAINT fk_member_cart_option_line FOREIGN KEY (line_id) REFERENCES member_cart_line (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS `order` (
    id BINARY(16) NOT NULL COMMENT 'UUID PK',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',

    base_price BIGINT NOT NULL COMMENT '결제 총 정가',
    sell_price BIGINT NOT NULL COMMENT '결제 총 판매가',
    kitchen_status VARCHAR(16) NOT NULL DEFAULT 'RECEIVED',
    kitchen_version BIGINT NOT NULL DEFAULT 1,
    cancel_reason VARCHAR(200) NULL,
    INDEX ix_order_kitchen_board (state, kitchen_status, created_at, id),

    PRIMARY KEY (`id`)
) COMMENT '주문';
CREATE TABLE IF NOT EXISTS `order_item` (
    id BINARY(16) NOT NULL COMMENT 'UUID PK',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',

    order_id BINARY(16) NOT NULL COMMENT '주문 ID',
    menu_item_id BINARY(16) NOT NULL COMMENT '선택된 메뉴 ID',
    base_price BIGINT NOT NULL COMMENT '상품 기본 정가',
    sell_price BIGINT NOT NULL COMMENT '상품 기본 판매가',
    quantity INT NOT NULL COMMENT '주문 수량',
    menu_name VARCHAR(100) NULL,
    line_position INT NULL,
    unit_base_amount BIGINT NULL,
    unit_sell_amount BIGINT NULL,

    PRIMARY KEY (`id`),
    CONSTRAINT fk_order_item_order FOREIGN KEY (`order_id`) REFERENCES `order`(`id`),
    CONSTRAINT fk_order_item_menu_item FOREIGN KEY (`menu_item_id`) REFERENCES `menu_item`(`id`)
) COMMENT '주문 항목';

CREATE TABLE IF NOT EXISTS `order_option_item` (
    id BINARY(16) NOT NULL COMMENT 'UUID PK',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',

    order_item_id BINARY(16) NOT NULL COMMENT '주문 항목 ID',
    menu_option_item_id BINARY(16) NOT NULL COMMENT '선택된 선택지 ID',
    base_price BIGINT NOT NULL COMMENT '선택지 정가 보정치',
    sell_price BIGINT NOT NULL COMMENT '선택지 판매가 보정치',
    option_position INT NULL,
    group_id BINARY(16) NULL,
    group_name VARCHAR(100) NULL,
    option_item_name VARCHAR(100) NULL,

    PRIMARY KEY (`id`),
    CONSTRAINT `fk_order_option_item_order_item` FOREIGN KEY (`order_item_id`) REFERENCES `order_item`(`id`),
    CONSTRAINT `fk_order_option_item_menu_option_item` FOREIGN KEY (`menu_option_item_id`) REFERENCES menu_option_item(`id`)
) COMMENT '주문 항목 옵션';

CREATE TABLE IF NOT EXISTS checkout_attempt (
    id BINARY(16) NOT NULL,
    user_id BINARY(16) NULL,
    kiosk_session_id BINARY(16) NULL,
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
    CONSTRAINT uk_checkout_kiosk_key UNIQUE (kiosk_session_id, request_key),
    CONSTRAINT ck_checkout_owner CHECK ((user_id IS NULL) <> (kiosk_session_id IS NULL)),
    CONSTRAINT uk_checkout_order UNIQUE (order_id),
    CONSTRAINT uk_checkout_paid_quote UNIQUE (paid_quote_id),
    CONSTRAINT uk_checkout_receipt UNIQUE (receipt_id),
    CONSTRAINT fk_checkout_user FOREIGN KEY (user_id) REFERENCES `user` (id),
    CONSTRAINT fk_checkout_order FOREIGN KEY (order_id) REFERENCES `order` (id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS simulated_pickup_message (
    order_id BINARY(16) NOT NULL,
    channel VARCHAR(16) NOT NULL,
    phone_number VARCHAR(16) NOT NULL,
    message VARCHAR(160) NOT NULL,
    accepted_at DATETIME(3) NOT NULL,
    PRIMARY KEY (order_id),
    CONSTRAINT ck_pickup_message_channel CHECK (channel IN ('SMS', 'KAKAO_ALIMTALK'))
) ENGINE=InnoDB;
