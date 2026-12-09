package com.example.cafemanagementsystem.common.entity;

import lombok.Getter;

/**
 * 도메인 예외의 HTTP 상태와 클라이언트에 공개할 코드 및 메시지.
 * */
@Getter
public enum BaseExceptionStatus {
    CATEGORY_NOT_FOUND(400, "해당 카테고리가 존재하지 않습니다."),
    INVALID_CATEGORY_WRITE(400, "BAD_REQUEST", "카테고리 이름과 상위 카테고리를 확인해 주세요."),
    CATEGORY_NAME_CONFLICT(409, "같은 상위 카테고리에 동일한 이름이 있습니다."),
    CATEGORY_CYCLE(409, "자신이나 하위 카테고리로 이동할 수 없습니다."),
    CATEGORY_NOT_EMPTY(409, "하위 카테고리나 메뉴가 있어 삭제할 수 없습니다."),
    CATEGORY_TREE_CHANGED(409, "카테고리 목록이 변경되었습니다. 다시 시도해 주세요."),
    INVALID_CATALOG_ID(400, "BAD_REQUEST", "카테고리 또는 메뉴 ID는 UUID 형식이어야 합니다."),
    INVALID_POPULAR_MENU_LIMIT(400, "BAD_REQUEST", "인기 메뉴 조회 건수는 1~100 사이의 정수여야 합니다."),
    MENU_NOT_FOUND(404, "NOT_FOUND", "메뉴를 찾을 수 없습니다."),
    MENU_CATEGORY_NOT_FOUND(404, "NOT_FOUND", "판매 중인 카테고리를 찾을 수 없습니다."),
    INVALID_MENU_OPTIONS(400, "BAD_REQUEST", "기존 옵션 그룹과 선택지의 소속 및 중복 여부를 확인해 주세요."),
    INVALID_CATALOG_IMAGE(400, "BAD_REQUEST", "읽을 수 있는 이미지 파일 한 장을 보내 주세요."),
    CATALOG_IMAGE_TOO_LARGE(413, "PAYLOAD_TOO_LARGE", "이미지는 5 MiB, 1600만 픽셀 이하여야 합니다."),
    UNSUPPORTED_CATALOG_IMAGE(415, "UNSUPPORTED_MEDIA_TYPE", "JPEG, PNG, WebP 이미지를 선택해 주세요."),
    IMAGE_STORAGE_UNAVAILABLE(503, "IMAGE_STORAGE_UNAVAILABLE", "이미지를 저장할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    CATALOG_IMAGE_EXPIRED(409, "이 환경에서 사용할 수 없는 이미지입니다. 파일을 다시 업로드해 주세요."),
    CATALOG_CHANGED(409, "메뉴 목록이 변경되었습니다. 카테고리의 전체 목록을 다시 확인해 주세요."),
    INVALID_CART_REQUEST(400, "BAD_REQUEST", "장바구니 항목, 수량 또는 버전을 확인해 주세요."),
    CART_VERSION_CONFLICT(409, "VERSION_CONFLICT", "저장된 장바구니가 변경되었습니다. 다시 확인해 주세요."),
    CART_MEMBER_REQUIRED(403, "FORBIDDEN", "회원 장바구니 견적에는 회원 로그인이 필요합니다."),
    SOLD_OUT(422, "품절된 메뉴가 있습니다."),
    MENU_UNAVAILABLE(422, "판매가 종료되었거나 현재 구매할 수 없는 메뉴가 있습니다."),
    INVALID_OPTIONS(422, "현재 메뉴의 옵션 구성을 확인해 주세요."),
    TOO_MANY_ACTIVE_QUOTES(429, "TOO_MANY_REQUESTS", "이 세션의 견적이 많습니다. 잠시 후 다시 시도해 주세요."),
    INVALID_CHECKOUT_REQUEST(400, "BAD_REQUEST", "주문 요청과 결제 시도 키를 확인해 주세요."),
    CHECKOUT_SESSION_ENDED(401, "SESSION_ENDED", "이용 세션이 종료되었습니다. 다시 시작해 주세요."),
    CUSTOMER_ORDER_NOT_FOUND(404, "NOT_FOUND", "주문을 찾을 수 없습니다."),
    INVALID_ORDER_HISTORY(400, "BAD_REQUEST", "주문 이력 조회 조건을 확인해 주세요."),
    QUOTE_EXPIRED(409, "현재 세션에 유효한 견적이 없습니다. 다시 견적을 받아 주세요."),
    QUOTE_CONSUMED(409, "이미 결제가 완료된 견적입니다."),
    PRICE_CHANGED(409, "상품 정보나 가격이 변경되었습니다. 견적을 다시 확인해 주세요."),
    IDEMPOTENCY_CONFLICT(409, "이 결제 시도 키를 다른 요청에 사용했습니다."),
    PAYMENT_DECLINED(422, "모의 결제가 거절되었습니다."),
    ACCOUNT_ROLE_REQUIRED(400, "BAD_REQUEST", "An account role is required"),
    STAFF_ROLE_REQUIRED(400, "BAD_REQUEST", "직원 또는 관리자 역할을 선택하세요."),
    INVALID_STAFF_LIST(400, "BAD_REQUEST", "직원 목록의 커서와 조회 건수(1~100)를 확인해 주세요."),
    INVALID_USERNAME(400, "BAD_REQUEST", "username must have between 1 and 100 characters"),
    INVALID_DISPLAY_NAME(400, "BAD_REQUEST", "name must have between 1 and 100 characters"),
    INVALID_PASSWORD(400, "BAD_REQUEST", "Password must be nonblank and at most 72 UTF-8 bytes"),
    INVALID_CREDENTIALS(401, "UNAUTHORIZED", "Invalid credentials"),
    INVALID_KITCHEN_QUERY(400, "주문 목록 조회 조건을 확인해 주세요."),
    INVALID_KITCHEN_REQUEST(400, "주문 상태 변경 요청을 확인해 주세요."),
    ORDER_NOT_FOUND(404, "주문을 찾을 수 없습니다."),
    VERSION_CONFLICT(409, "주문 상태가 변경되었습니다. 최신 상태를 확인해 주세요."),
    INVALID_STATUS_TRANSITION(409, "현재 주문 상태에서 수행할 수 없는 작업입니다."),
    STAFF_ACCOUNT_NOT_FOUND(404, "NOT_FOUND", "Staff account not found"),
    USERNAME_ALREADY_REGISTERED(409, "CONFLICT", "Username is already registered"),
    SERVER_NOT_AVAILABLE(500, "서버 내부 오류가 발생했습니다.");

    private final int code;
    private final String errorCode;
    private final String message;

    BaseExceptionStatus(int code, String message) {
        this(code, null, message);
    }

    BaseExceptionStatus(int code, String errorCode, String message) {
        this.code = code;
        this.errorCode = errorCode == null ? name() : errorCode;
        this.message = message;
    }
}
