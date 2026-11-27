package com.example.cafemanagementsystem.domains.menu.entity;

/** 메뉴 판매 상태 (CUS-05 품절 표시, STF-11 판매 상태 변경) */
public enum MenuStatus {
    ON_SALE,    // 판매 중
    SOLD_OUT,   // 품절 (고객 화면에는 보이지만 주문 불가)
    HIDDEN      // 숨김 (고객 화면에서 안 보임)
}