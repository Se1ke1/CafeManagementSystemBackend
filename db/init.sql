-- Apply to a new or existing schema before starting the rds profile.
-- The legacy `user` table contains only IDs and JPA discriminators. Leave its
-- rows intact. Authentication looks up accounts only in `cafe_users`.
CREATE TABLE IF NOT EXISTS `cafe_users` (
    `id` VARCHAR(36) NOT NULL,
    `username` VARCHAR(100) NOT NULL,
    `active_username` VARCHAR(100) NULL,
    `password` VARCHAR(255) NOT NULL,
    `name` VARCHAR(100) NOT NULL,
    `role` VARCHAR(16) NOT NULL,
    `state` BIT(1) NOT NULL,
    `created_at` DATETIME(6) NOT NULL,
    `updated_at` DATETIME(6) NOT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_cafe_users_active_username` UNIQUE (`active_username`),
    CONSTRAINT `ck_cafe_users_role` CHECK (`role` IN ('USER', 'EMPLOYEE', 'ADMIN'))
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin;
