package com.example.cafemanagementsystem.domains.users.entity;

/** 직원 권한. MANAGER는 메뉴 관리/감사 로그/백업까지, STAFF는 주문 처리만 가능합니다. */
public enum Role {
    MANAGER,
    STAFF
}