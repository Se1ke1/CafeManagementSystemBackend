DROP TABLE IF EXISTS `menu_option_item`;
DROP TABLE IF EXISTS `menu_option`;
DROP TABLE IF EXISTS `menu_item`;
DROP TABLE IF EXISTS `category`;
DROP TABLE IF EXISTS `user`;
CREATE TABLE IF NOT EXISTS `category` (
    id BINARY(16) NOT NULL COMMENT 'UUID PK',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',
    category_name VARCHAR(100) NOT NULL COMMENT '카테고리명',
    upper_category BINARY(16) NULL COMMENT '상위 카테고리',
    PRIMARY KEY (`id`),
    CONSTRAINT fk_category_upper_category FOREIGN KEY (`upper_category`) REFERENCES category(`id`)
) COMMENT '카테고리';



CREATE TABLE IF NOT EXISTS `menu_item` (
	id BINARY(16) NOT NULL COMMENT 'UUID PK',
	created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',
    description VARCHAR(255) NULL COMMENT '설명',
    image_url VARCHAR(255) NULL COMMENT '이미지 URL',
    base_price BIGINT NOT NULL DEFAULT 0 COMMENT '정가',
    sell_price BIGINT NOT NULL DEFAULT 0 COMMENT '판매가',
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
    base_price BIGINT NOT NULL DEFAULT 0 COMMENT '정가(변동치)',
    sell_price BIGINT NOT NULL DEFAULT 0 COMMENT '판매가(변동치)',
    PRIMARY KEY(`id`),
    CONSTRAINT fk_menu_option_menu_option_item FOREIGN KEY (`menu_option_id`) REFERENCES menu_option_item(`id`)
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