package com.example.cafemanagementsystem.common.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Comment;

import java.util.Date;

@Entity
@Table
@Getter
@RequiredArgsConstructor
public class BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Comment("UUID PK")
    private String id;

    @Comment("등록일")
    @Column(name = "created_at", nullable = false)
    private Date createdAt;

    @Setter
    @Comment("갱신일")
    @Column(name = "updated_at", nullable = false)
    private Date updatedAt;

    @Setter
    @Comment("논리 삭제 여부")
    @Column(name = "state", nullable = false)
    private Boolean state;
}
