-- Run once in the development database before starting the rds profile.
-- User and Manager share this table through JPA single-table inheritance.
CREATE TABLE IF NOT EXISTS `user` (
    `id` VARCHAR(255) NOT NULL,
    `dtype` VARCHAR(31) NOT NULL,
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4;
