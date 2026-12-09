package com.example.cafemanagementsystem.domains.menu.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

@Entity
@Table(name = "catalog_image_lifecycle")
@Getter
public class CatalogImageRecord {
    @Id
    @Column(name = "storage_id", length = 384, nullable = false)
    private String storageId;

    @Column(name = "unreferenced_since_ms")
    private Long unreferencedSinceMs;

    @Column(nullable = false)
    private boolean retiring;

    public void referenced() {
        unreferencedSinceMs = null;
    }

    public void unreferenced(long nowMillis) {
        unreferencedSinceMs = nowMillis;
    }

    public void retire() {
        retiring = true;
    }
}
