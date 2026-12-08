-- Older init_full.sql linked an option item to another item instead of its group.
-- Replace that legacy constraint in one ALTER; an invalid group ID fails the ALTER
-- without deleting or rewriting any item. Already-correct schemas need no change.
SET @legacy_group_fk = (
    SELECT CONSTRAINT_NAME
    FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'menu_option_item' AND COLUMN_NAME = 'menu_option_id'
      AND REFERENCED_TABLE_NAME = 'menu_option_item'
);
SET @repair_group_fk = IF(@legacy_group_fk IS NULL, 'SELECT 1',
    CONCAT('ALTER TABLE menu_option_item DROP FOREIGN KEY `', REPLACE(@legacy_group_fk, '`', '``'),
           '`, ADD CONSTRAINT fk_menu_option_item_group FOREIGN KEY (menu_option_id) REFERENCES menu_option(id)'));
PREPARE repair_group_fk FROM @repair_group_fk;
EXECUTE repair_group_fk;
DEALLOCATE PREPARE repair_group_fk;
