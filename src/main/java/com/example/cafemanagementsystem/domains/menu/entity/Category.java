package com.example.cafemanagementsystem.domains.menu.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;


/**
 * 메뉴 카테고리
 * */
@Getter
@Entity
@Table(name = "category")
@SuperBuilder
@RequiredArgsConstructor
@AllArgsConstructor
public class Category extends BaseEntity {

    /**
     * 카테고리 명
     * */
    @Setter
    @Comment("카테고리 명")
    @Column(name = "category_name", nullable = false)
    private String categoryName;

    @Setter
    @Comment("상위 카테고리")
    @JoinColumn(name = "upper_category", nullable = true, referencedColumnName = "id")
    @ManyToOne(fetch = FetchType.LAZY)
    private Category upperCategory;

    public void withdraw() {
        markInactive();
    }
}
/*
CREATE TABLE IF NOT EXISTS `category` (
    id BINARY(16) NOT NULL COMMENT 'UUID PK',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '등록일',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '갱신일',
    state BOOLEAN NOT NULL DEFAULT TRUE COMMENT '논리 삭제 여부',
    category_name VARCHAR(100) NOT NULL COMMENT '카테고리명',
    upper_category BINARY(16) NOT NULL COMMENT '상위 카테고리',
    PRIMARY KEY (`id`),
    CONSTRAINT fk_category_upper_category FOREIGN KEY (`upper_category`) REFERENCES category(`id`)
) COMMENT '카테고리';


*/
