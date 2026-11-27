package com.example.cafemanagementsystem.common.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum Role {
    ADMIN,
    EMPLOYEE,
    USER,
    GUEST
}
