-- Catalog identifiers remain readable after a menu or choice is removed.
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
