CREATE TABLE IF NOT EXISTS catalog_image_lifecycle (
    storage_id VARCHAR(384) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    unreferenced_since_ms BIGINT NULL,
    retiring BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (storage_id)
);
