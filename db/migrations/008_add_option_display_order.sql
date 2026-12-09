-- Existing groups and choices keep their previous ordering by UUID until an administrator edits the menu.
SET @add_group_position = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'menu_option' AND column_name = 'display_order'
), 'SELECT 1', 'ALTER TABLE menu_option ADD COLUMN display_order INT NOT NULL DEFAULT 0');
PREPARE add_group_position FROM @add_group_position;
EXECUTE add_group_position;
DEALLOCATE PREPARE add_group_position;

SET @add_choice_position = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'menu_option_item' AND column_name = 'display_order'
), 'SELECT 1', 'ALTER TABLE menu_option_item ADD COLUMN display_order INT NOT NULL DEFAULT 0');
PREPARE add_choice_position FROM @add_choice_position;
EXECUTE add_choice_position;
DEALLOCATE PREPARE add_choice_position;
