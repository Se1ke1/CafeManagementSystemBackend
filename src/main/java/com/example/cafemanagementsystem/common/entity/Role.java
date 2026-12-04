package com.example.cafemanagementsystem.common.entity;

public enum Role {
    ADMIN,
    EMPLOYEE,
    USER,
    GUEST;

    public boolean isStaff() {
        return this == ADMIN || this == EMPLOYEE;
    }
}
