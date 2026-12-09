# 카페 관리 시스템 BE·FE 인터페이스 DTO 설계서

**2026-12-04 · 팀 검토용 v0.1**

Spring, 고객용 `userapp`, 현장 키오스크 `my-app`, 직원용 `staffapp`이 주고받을 JSON 계약이다. [OpenAPI 명세](./api-contract.openapi.yaml)에 경로별 요청·응답, 필수 필드, null 허용 여부, 열거형, 오류 상태, 예시를 정의했다. 이 문서에는 구현자가 양쪽에서 같은 판단을 내려야 하는 업무 규칙을 담았다.

기준 자료는 [요구사항 명세](../Requirement.md), 4주차 회의록의 사용자·관리자·BE 요구사항, 현재 Spring 컨트롤러와 세 FE의 실제 호출이다. 기준 서버는 `feat/user-and-auth`의 `3734d90`에 로컬 주문 엔티티 수정을 포함한다. 4주차에서 취소선 처리한 마이페이지와 별개로 **회원 본인 주문 이력 조회**는 포함한다.

## 1. 경로와 구현 상태 읽기

아래 표의 경로는 **브라우저의 `/api` 다음 부분**이다. 예를 들어 직원 로그인은 브라우저에서 `POST /api/manager/login`, Spring에서 `POST /app/manager/login`이다. 세 앱의 일반 프록시는 `/api/* → /app/*`이며, `GET /api/health`만 `/actuator/health`로 전달한다. 키오스크 주문에는 아래의 전용 게이트웨이 조건도 적용한다.

| OpenAPI의 `x-implementation` | 의미 | 해당 예 |
| --- | --- | --- |
| `current` | 현재 HTTP 계약을 유지한다. | 공개 카탈로그 조회·변경 SSE, 관리자 카테고리 등록·변경·삭제, 관리자 메뉴 등록·조회·수정·삭제·판매 상태·진열 순서 변경, S3 이미지 업로드, 계정·세션·CSRF, 회원 장바구니·이력, 회원·키오스크 견적·모의 결제·영수증, 직원 주방 보드·주문 상세·상태 변경, 주문 SSE |
| `change` | 현재 컨트롤러나 대응 기능이 있지만 경로·접근 규칙·응답 중 수정이 필요하다. | — |
| `proposed` | 새로 구현할 HTTP 계약이다. | 운영 설정 |

### 공통 자료형

| 전송 규칙 | Java / TypeScript에서의 의미 |
| --- | --- |
| 리소스 ID | JSON 문자열 UUID. Java는 `UUID` 또는 기존 `String`, TS는 `string`. 숫자로 파싱하지 않는다. `orderNo`는 표시용 문자열이고 `orderId`는 API 경로에 쓰는 내부 UUID다. |
| 금액 | 통화는 KRW, 단위는 1원. 정수만 사용한다. Java는 `long/Long`, TS는 안전한 정수 `number`. 상품·합계는 0 이상, 옵션 가격 보정치는 음수도 허용한다. 옵션 적용 후 한 개 가격은 정가·판매가 각각 0 이상이어야 한다. |
| 일시 | 시간대를 포함한 ISO 8601 문자열. BE는 UTC로 반환하고 FE는 표시할 때 변환한다. Java `Instant`, TS `string`. |
| 필드·목록 | 키는 camelCase. OpenAPI의 `required`가 키의 필수 여부, `null` 타입이 값의 부재를 뜻한다. 빈 목록은 `[]`. 직원·관리자 계정 수정에서 생략 또는 null은 기존 값 유지다. 전체 교체용 DTO에서는 필수 키를 모두 보낸다. |
| 목록과 페이지 | 카테고리·메뉴는 배열. 주문 이력·직원 보드·계정·운영 이력은 `{items, nextCursor}`. 기본 20건, 최대 100건. 다음 페이지가 없으면 `nextCursor: null`. 필터를 바꾸면 커서를 버린다. |
| 언어와 주문 방식 | UI 언어 `ko/en`은 FE 기기 설정이다. 메뉴명·옵션명은 관리자가 입력한 값을 표시한다. 포장/매장 선택 `TAKE_OUT/DINE_IN`은 주문에 저장한다. |

성공 JSON에는 `success: true`, 결과를 담은 `data`, `error: null`을 보낸다. 현행 계정 삭제·로그아웃은 HTTP 200과 `data: null`을 반환한다. 카탈로그 삭제도 같은 형식으로 통일하도록 제안한다. 현재 카테고리 삭제의 성공 값은 `data: true`다. 실패 시에는 `success: false`, `data: null`, `error: {code, message}`가 온다. SSE 연결 후의 이벤트 형식은 6절에 정의한다. [현재 공통 응답](../src/main/java/com/example/cafemanagementsystem/common/entity/BaseResponse.java)

```json
{"success":true,"data":{"role":"GUEST"},"error":null}
```

```json
{"success":false,"data":null,"error":{"code":"PRICE_CHANGED","message":"가격이 변경되었습니다. 견적을 다시 확인해 주세요."}}
```

### 세션·권한

- 첫 변경 요청 전에 `GET /csrf`로 `{headerName, parameterName, token}`을 받는다. 같은 세션 쿠키로 변경 요청을 보내며, `headerName`을 헤더 이름으로, `token`을 값으로 사용한다. 기본 이름은 `X-CSRF-TOKEN`이다. 로그인·로그아웃으로 세션이 바뀌면 토큰도 다시 받는다.
- 공개 메뉴는 모든 역할이 본다. 웹·모바일 주문과 장바구니는 로그인한 `USER`만, 주방 업무는 `EMPLOYEE`와 `ADMIN`, 계정·상품·운영 관리는 `ADMIN`만 수행한다. 고객 화면의 비회원 주문 선택은 현장 키오스크에서 제공한다.
- 현장 `/kiosk/orders` 및 하위 경로는 신뢰된 키오스크 게이트웨이가 Spring 요청에 `X-Kiosk-Key`를 넣고 현재 고객 세션을 전달한다. 브라우저 DTO에는 기기 키를 넣지 않는다. 웹의 일반 rewrite에는 키를 설정하지 않는다. 비회원은 현재 이용 세션이 만든 주문만 조회·취소·구독한다. 다음 손님에게 넘기기 전 세션을 종료하고 주문 상태를 비운다. 게스트 계정 레코드는 생성하지 않는다.
- 공개 카테고리와 메뉴 목록·인기·상세는 세션 없이 조회할 수 있다. 공개 견적에는 현재 세션의 CSRF 토큰을 사용한다. 현장 주문의 생성·취소·상세·상태·영수증·SSE는 기기 키와 고객 세션을 확인한다. [Spring 권한 설정](../src/main/java/com/example/cafemanagementsystem/common/security/AccountSecurityConfiguration.java)

## 2. 가입·인증·계정 관리

| 기능 · 경로 | 요청 | 성공 시 `data` |
| --- | --- | --- |
| `GET /health`, `GET /csrf`, `GET /me` | 본문 없음 | 각각 `Health`, `CsrfToken`, `CurrentAccount` |
| `POST /users/register` | `CustomerRegistration {id, password, name}` | 201 `Account`, 역할은 USER |
| `POST /users/login`, `/manager/login`, `/admin/login` | `LoginRequest {id, password}` | 200 `Account`, 해당 역할의 세션 시작 |
| `POST /logout` | 본문 없음 | 200 null |
| `GET /admin/accounts` | 선택 쿼리 `role`(EMPLOYEE 또는 ADMIN), `cursor`, `limit`(1~100, 기본 20) | `AccountPage {items, nextCursor}`. 활성 직원·관리자를 UUID 오름차순으로 반환한다. 다음 페이지는 직전 응답의 `nextCursor`로 조회하며, 마지막 페이지의 값은 `null`이다. |
| `POST /admin/accounts` | `StaffRegistration {id, password, name, role}` | 201 `Account`, role은 EMPLOYEE 또는 ADMIN |
| `PATCH /admin/accounts/{accountId}` | `StaffUpdate {name?, password?}` | `Account` |
| `DELETE /admin/accounts/{accountId}` | 본문 없음 | 200 null, 계정 비활성화 |

**같은 이름의 `id`가 문맥에 따라 다르다.** 가입·로그인 본문의 `id`는 사람이 입력하는 로그인명이다. 응답 `Account {id, username, name, role}`의 `id`와 관리 경로의 `accountId`는 UUID다. 비로그인 `GET /me`는 `{"role":"GUEST"}`만 반환한다. 이름·로그인명은 앞뒤 공백 제거 후 1~100자, 비밀번호는 공백만 입력할 수 없고 UTF-8 72바이트 이하다. 고객 가입 UI는 역할을 보내지 않는다. 가입 성공 후 로그인 API를 별도로 호출한다. [현행 계정 DTO](../src/main/java/com/example/cafemanagementsystem/domains/users/payload/UserPayloads.java)

## 3. 카탈로그·이미지·상품 관리

| 핵심 DTO | 필드와 용도 |
| --- | --- |
| `Category` / `CategoryWrite` | 응답은 `id, categoryName, parentId`. 쓰기는 `categoryName, parentId`. 루트는 `parentId: null`. FE가 ID를 연결해 트리를 구성한다. |
| `MenuSummary` | `id, categoryId, name, imageUrl, basePrice, sellPrice, status, isPopular, displayOrder`. 상품 한 개의 정가와 판매가다. `SOLD_OUT`은 화면에 품절 표시, `HIDDEN`은 고객 목록에서 제외한다. |
| `MenuDetail` | 요약 필드 전체에 `description, optionGroups[]`를 추가한다. 옵션이 없으면 빈 배열이다. |
| `OptionGroup` | `id, name, description, imageUrl, required, multiple, items[]`. 필수·단일은 정확히 1개, 필수·복수는 1개 이상, 선택·단일은 0~1개, 선택·복수는 0개 이상을 고른다. 선택 그룹의 ‘선택 없음’은 FE가 표시한다. |
| `OptionItem` | `id, name, description, imageUrl, basePrice, sellPrice`. 두 가격은 상품 단가에 더할 **선택지 한 개의 증감분**이다. |
| `MenuCreate` / `MenuWrite` | 상품의 `categoryId, name, description, imageUrl, basePrice, sellPrice, status, isPopular, optionGroups[]` 전체. 생성 요청은 그룹·선택지의 ID를 받지 않는다. 수정 요청은 기존 항목의 ID를 유지하고 새 항목만 ID를 생략한다. 상품·그룹·선택지 설명은 최대 255자다. |

| 범위 | 엔드포인트 · 결과 |
| --- | --- |
| 고객 조회 | `GET /category` → `Category[]`, `GET /menu?categoryId=…` → `MenuSummary[]`, `GET /menu/{menuId}` → `MenuDetail`, `GET /menu/popular?limit=5` → `MenuSummary[]`, `GET /menu/stream` → SSE |
| 관리자 카테고리 | `POST /admin/category` → 201 `Category`, `PUT /admin/category/{categoryId}` → 200 `Category`, `DELETE /admin/category/{categoryId}` → 200 null. 세 요청 모두 관리자 세션과 CSRF 토큰이 필요하다. |
| 관리자 상품 조회 | `GET /admin/menu?categoryId=…&status=…` → `MenuSummary[]`, `GET /admin/menu/{menuId}` → `MenuDetail`. 숨김 상품도 포함한다. |
| 상품 등록·수정·삭제 | `POST /admin/menu` → 201 `MenuDetail`, `PUT /admin/menu/{menuId}` → `MenuDetail`, `DELETE /admin/menu/{menuId}` → null |
| 품절·판매 재개·숨김 | `PATCH /admin/menu/{menuId}/status`에 `{status}` → `MenuDetail`. `ON_SALE`만 신규 장바구니 담기·결제가 가능하다. |
| 진열 순서 | `PUT /admin/menu/display-order`에 `{categoryId,menuIds:[…]}` → 저장된 순서의 `MenuSummary[]` |
| 이미지 등록 | `POST /admin/images`에 multipart 필드 `file` 1개 → 201 `{imageUrl}`. 같은 API를 상품·그룹·선택지에서 각자 사용한다. |

같은 상위 분류에서의 이름 중복과 자기 자신·자손으로의 이동은 409다. 활성 하위 카테고리나 상품이 있으면 삭제도 409다. 숨김·품절 상품도 이 검사에 포함한다. 카테고리 이름이나 상위 분류가 바뀌어도 UUID는 유지된다. 커밋 후 고객 앱과 키오스크는 `CATEGORY` 변경 이벤트를 받아 분류 경로를 갱신하며, 선택 중인 분류를 삭제하면 전체 메뉴를 연다.

메뉴 생성 시 그룹·선택지 ID는 모두 생략한다. 수정 시 포함한 기존 ID는 같은 메뉴와 해당 그룹의 항목이어야 한다. 전체 교체에서 제외된 항목은 향후 판매에서 제외하며 주문 스냅숏은 유지한다. 상품·그룹·선택지 저장은 한 트랜잭션이다.

카테고리 내 상품은 `displayOrder`, 동률이면 `id` 오름차순이다. 새 메뉴는 마지막에 추가한다. 정렬 요청에는 해당 카테고리의 숨김 포함 전체 활성 메뉴를 한 번씩 넣는다. 인기 메뉴는 1차 구현에서 관리자가 지정한 `isPopular`를 사용한다. 고객용 전체·인기 목록은 숨김을 제외하고 같은 표시 규칙을 적용한다.

등록과 삭제는 메뉴 ID로, 진열 순서 변경은 해당 카테고리 ID로 `changed` 이벤트를 발행한다. 삭제한 메뉴는 관리자·고객 목록에서 제외되고 상세 요청은 404를 반환한다. 결제된 주문과 영수증은 결제 시점에 저장한 상품명·선택지·수량·금액으로 조회한다.

메뉴·옵션 그룹·선택지의 `imageUrl`은 각각 null을 허용한다. 관리자 세션과 CSRF 헤더로 JPEG·PNG·WebP 파일을 한 장 업로드하면 Spring이 실제 이미지와 픽셀 수를 검사하고 새 S3 객체의 CloudFront URL을 `data.imageUrl`로 반환한다. 한 장당 5 MiB, 가로×세로 16,000,000픽셀까지 허용한다. 잘못된 파일은 400, 크기·픽셀 초과는 413, 미지원 형식은 415, S3 저장 실패는 503이다.

staffapp은 새 URL을 해당 단계에만 넣고 메뉴 등록·수정으로 저장한다. 커밋 후 `changed` 이벤트가 발생하면 고객 앱과 키오스크가 목록과 열린 상세를 다시 읽는다. 기존 그룹·선택지 ID를 유지하므로 이미지 교체 전 선택도 보존된다. [이미지 저장소·캐시 관리](./catalog-images.md)

## 4. 장바구니와 견적

| 경로 | 요청 → 응답 | 처리 규칙 |
| --- | --- | --- |
| `GET /users/cart` | 본문 없음 → `CartView` | 로그인한 회원의 장바구니를 복원한다. 최초 상태는 `version: 0, items: []`, 두 합계는 0이다. |
| `PUT /users/cart` | `CartReplace {expectedVersion,items:CartItemInput[]}` → `CartView` | 담기·수량 변경·한 줄 삭제가 모두 전체 목록 교체다. `items: []`는 전체 비움이다. 버전 불일치는 409. |
| `POST /orders/quote` | `QuoteRequest {items:CartItemInput[],cartVersion?}` → `PriceQuote` | 현재 세션에 묶인 `quoteId, expiresAt, items:PricedLine[], totalBaseAmount, totalSellAmount`를 발급한다. 주문·결제는 발생하지 않는다. |

- `CartItemInput`은 `{menuId, quantity, optionItemIds}`다. 가격을 보내지 않는다. 수량은 줄당 1~99개다. 같은 메뉴라도 옵션 조합이 다르면 다른 줄이다. FE는 선택지 ID를 문자열로 정렬해 같은 조합의 수량을 합친다. BE도 순서에 무관하게 동일 조합을 판별하고 수량 상한을 검증한다.
- `CartView.items[]`는 원래 `selection`과 `availability, pricing`을 제공한다. 정상 줄의 `pricing`은 `PricedLine`이다. 품절·판매 종료·옵션 변경 줄은 `pricing: null`이며, 복원·삭제할 항목을 알아볼 수 있도록 마지막 저장 시 상품·선택지 이름인 `lastSelectionLabel`을 함께 준다. 구매 불가 줄이 있으면 전체 합계는 null이고 주문 전 이를 정리하도록 안내한다.
- 비회원은 키오스크의 로컬 장바구니를 사용하고 고객 교대 시 비운다. 회원 장바구니 저장 API에는 본인만 접근한다. 화면은 수량 변경 시 같은 산식으로 즉시 재계산하고 결제창에는 마지막 서버 견적을 표시한다.
- 회원이 **저장된 장바구니 전체**를 결제하면 견적 요청에 그 `cartVersion`을 붙인다. 서버는 항목과 버전이 일치하는지 확인한다. 주문 확정 때 버전이 그대로이면 그 장바구니를 같은 트랜잭션에서 비운다. 직접 선택 주문과 비회원은 `cartVersion`을 생략하고 회원 장바구니를 건드리지 않는다.
- 견적은 발급한 세션에서 5분간 유효하다. 중복 선택지 ID, 잘못된 소속·필수 옵션, 구매 불가 상품을 검증한다. 후속 주문 생성 단계에서 견적의 세션·만료 시각·현재 판매 상태·가격을 다시 확인한다.
- `userapp`에서 회원가입 후 로그인하면 저장된 회원 장바구니를 불러온다. 비회원이 둘러보며 고른 상품은 해당 화면 세션에만 보관한다. 기존 MySQL에는 [장바구니 마이그레이션](../db/migrations/005_add_member_cart.sql)을 적용한다.

## 5. 주문·모의 결제·영수증

아래 표에서 `{channel}`에는 회원 웹·모바일의 `users` 또는 현장 전용 `kiosk`가 들어간다. 키오스크에서 로그인한 회원의 주문에는 회원 식별자도 연결해 웹 주문 이력에서 조회할 수 있게 한다. 비회원은 같은 현장 이용 세션 내에서 조회한다. 본인 소유가 아닌 단건 주문은 404를 반환한다.

키오스크에서 기존 회원이 로그인하면 단말은 `GET /me`로 확인한 고객 UUID를 보관한다. 회원 견적과 현장 주문 생성에는 `X-Expected-Member-Id` 헤더를 붙인다. Spring은 현재 인증한 회원과 대조해 세션 만료나 계정 변경 시 `401 SESSION_ENDED`를 반환하고 주문을 중단한다. 주문 소유자는 Spring 인증 정보에서 결정한다. 키오스크는 직접 선택한 품목만 결제하므로 회원이 웹에 저장한 장바구니는 유지된다. 회원은 단말 이용을 끝낸 뒤에도 userapp의 **내 주문**에서 같은 주문과 영수증을 열 수 있다.

| 경로 | 요청 | 성공 시 `data` |
| --- | --- | --- |
| `POST /{channel}/orders` | `CreateOrder`, 헤더 `Idempotency-Key` | 201 `OrderDetail`. 주문 UUID·호출번호·결제 결과를 한 번에 받는다. |
| `GET /users/orders?cursor=…&limit=…` | 본문 없음 | `OrderHistory {items:OrderSummary[],nextCursor}`, 본인 주문을 최신순으로 조회한다. |
| `GET /users/orders/stream` | 회원 세션 | 본인의 모든 주문에 대한 `OrderChanged` 이벤트. 주문이 없는 회원도 신규 주문부터 받을 수 있다. |
| `GET /{channel}/orders/{orderId}` | 본문 없음 | `OrderDetail`, 결제 시점의 품목과 결제 정보 |
| `GET /{channel}/orders/{orderId}/status` | 본문 없음 | `OrderState {orderId,orderNo,status,version,updatedAt,message}` |
| `GET /{channel}/orders/{orderId}/receipt` | 본문 없음 | `OrderReceipt {receiptId,issuedAt,order:OrderDetail}` |
| `POST /{channel}/orders/{orderId}/cancel` | `CancelOrder {expectedVersion,reason?}` | `OrderState`. 취소·환불 조건은 6절을 따른다. |
| `GET /{channel}/orders/{orderId}/stream` | SSE 연결 | 본인 주문의 `OrderChanged` 이벤트 |

### 결제창에서 보내는 값

다음은 `POST /api/users/orders`의 요청 본문이다. 결제 버튼을 누른 시점에 UUID를 한 번 생성해 `Idempotency-Key` 헤더로 보낸다. 견적 발급에 사용한 세션과 CSRF 헤더를 함께 사용한다.

```json
{
  "quoteId": "00000000-0000-4000-8000-000000000030",
  "orderType": "TAKE_OUT",
  "payment": {"method": "MOBILE_PAY", "provider": "KAKAO_PAY"},
  "notification": {"channel": "ORDER_NUMBER"}
}
```

| 선택 | 허용 값과 결과 |
| --- | --- |
| 결제 수단 | 체크카드 `DEBIT_CARD`, 신용카드 `CREDIT_CARD`는 `method`만 전달한다. 간편결제 `MOBILE_PAY`는 `provider: KAKAO_PAY 또는 TOSS_PAY`를 함께 보낸다. |
| 결제 결과 | 4주차 범위는 모의 결제다. 선택 필드 `mockResult`는 기본 `APPROVED`, 거절 재현은 `DECLINED`다. 승인 시 `PaymentView {id,selection,status,amount,paidAt,refundedAt}`를 반환하며 결제 금액은 `totalSellAmount`다. 거절은 HTTP 422이며 주문·영수증 생성, 알림 발송, 장바구니 비우기를 수행하지 않는다. |
| 수령 알림 | 고객 웹과 키오스크 모두 `ORDER_NUMBER`, `SMS`, `KAKAO_ALIMTALK` 중 하나를 선택한다. 호출번호는 `channel`만, 문자·알림톡은 국가번호를 포함한 `phoneNumber`도 보낸다. 주문·영수증에는 `notificationChannel`을 반환한다. |
| 중복 요청 | 같은 주문 주체·채널에서 같은 키와 본문으로 재전송하면 최초 결과를 돌려준다. 통신이 끊겨 재시도할 때도 같은 키를 쓴다. 같은 키의 다른 본문과 다른 키를 사용한 이미 결제된 견적은 409다. 결제 거절 후 새로 시도하려면 새 키를 쓴다. |

BE는 승인된 결제와 주문·영수증, 해당하는 회원 장바구니 비우기를 함께 확정한다. 저장된 장바구니가 그 사이 변경되면 409로 종료하고 결제를 확정하지 않는다.

직원이 제조 중인 주문을 `READY`로 바꾸면 호출번호 주문은 커밋 후 전송되는 주문 변경 이벤트로 고객 화면에 호출번호를 표시한다. 문자·알림톡 주문은 선택한 가상 메시징 API의 수신함에 주문번호와 수신 대상을 기록한다. 수신함 접수와 제조 완료는 한 트랜잭션이며, 주문 ID가 수신함의 기본 키다. 같은 상태 변경을 다시 요청하거나 영수증을 다시 열어도 접수 기록은 한 건이다. 문자·알림톡 전송은 시뮬레이션이다.

### 두 가격을 영수증까지 보존하는 방법

`OrderSummary`에는 `id, orderNo, orderType, status, version, createdAt, updatedAt, items, totalBaseAmount, totalSellAmount`가 있다. 이력 목록만 받아도 4주차에서 요구한 주문별 상품·선택지·정가·판매가를 표시할 수 있다. `OrderDetail`은 여기에 `payment, notificationChannel`을 더한다.

- `items[]`의 `PricedLine`은 상품의 `menuId, menuName, quantity, basePrice, sellPrice`, 선택지 목록 `selectedOptions`, 옵션 포함 단가와 줄 합계를 담는다.
- 각 `OptionPriceSnapshot`은 `groupId, groupName, optionItemId, optionItemName, basePrice, sellPrice`를 보존한다. 선택지가 없으면 `selectedOptions: []`다.
- 정가 단가 `unitBaseAmount = basePrice + Σ(선택지.basePrice)`, 정가 줄 합계 `lineBaseAmount = unitBaseAmount × quantity`다. 판매가도 `sellPrice → unitSellAmount → lineSellAmount` 순서로 독립 계산한다. 주문 총액은 각 줄 합계의 합이다.
- 결제 시점의 상품·선택지 ID와 이름, 가격, 수량을 저장한다. 주문 이력·상세·영수증은 이후 상품 수정이나 판매 종료 시에도 당시 값을 표시한다. 영수증 재조회는 같은 `receiptId, issuedAt`을 돌려주며 취소 후에는 최신 주문·환불 상태를 함께 표시한다.

| 결제 예시 | 수량 | 정가 단가 | 판매가 단가 | 정가 줄 합계 | 판매가 줄 합계 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 카페라테 + 귀리 우유 + 샷 추가 | 2 | 5,000 + 500 + 500 = 6,000 | 4,500 + 300 + 500 = 5,300 | 12,000 | 10,600 |
| 쿠키 | 1 | 3,000 | 2,800 | 3,000 | 2,800 |
| **주문 A017** | | | | **15,000원** | **13,400원** |

같은 주문의 견적·주문 생성 응답·영수증 JSON은 [OpenAPI 명세](./api-contract.openapi.yaml)의 `PriceQuote`, `OrderDetail`, `OrderReceipt` 예시에 있다.

## 6. 직원 주문 처리·실시간 반영

| 경로 | 입력 | 출력 |
| --- | --- | --- |
| `GET /manager/orders` | 선택 쿼리 `status, cursor, limit` | `KitchenBoard {items:KitchenTicket[],nextCursor}`. 접수·제조 중·수령 대기 주문을 오래된 순서로 반환한다. 티켓에는 주문 UUID, 상태, 버전, 생성 시각, 판매 총액 및 메뉴명·수량·선택지가 들어간다. |
| `GET /manager/orders/{orderId}` | 주문 UUID | 회원 주문은 결제 시점의 `OrderDetail`, 결제 기록이 없는 기존 주문은 메뉴·옵션·수량이 담긴 `KitchenTicket`. |
| `PATCH /manager/orders/{orderId}/status` | `ChangeOrderStatus {expectedVersion,status}` | `KitchenOrderState {orderId,status,version,updatedAt}` |
| `POST /manager/orders/{orderId}/cancel` | `CancelOrder {expectedVersion,reason?}` | `KitchenOrderState`. 접수 단계에서 취소하고 전달한 사유를 저장한다. |
| `GET /manager/orders/stream` | 직원 또는 관리자 세션 | 주방 주문의 `OrderChanged` 이벤트 |

| 현재 상태 | 가능한 다음 상태 | 처리 주체 |
| --- | --- | --- |
| `RECEIVED` 접수 | `PREPARING` 제조 시작 / `CANCELLED` 취소 | 제조 시작은 직원·관리자. 취소는 주문 소유자 또는 직원·관리자. |
| `PREPARING` 제조 중 | `READY` 수령 대기 | 직원·관리자 |
| `READY` 수령 대기 | `COMPLETED` 제공 완료 | 직원·관리자 |
| `COMPLETED`, `CANCELLED` | 최종 상태 | 이력·영수증 조회 가능 |

주문은 버전 1에서 시작하고 상태가 바뀔 때마다 1씩 증가한다. 회원의 취소와 직원의 제조 시작이 겹치면 먼저 처리한 요청만 성공하고, 다른 요청은 409를 받아 최신 상태를 다시 읽는다. 회원 주문을 취소하면 같은 트랜잭션에서 모의 결제 전액을 환불하고 `refundedAt`을 기록한다. 취소된 주문은 주방 보드에서 제외되며 회원의 이력과 영수증에는 남는다.

| SSE 주소 | 이벤트 이름 | JSON `data`와 FE 동작 |
| --- | --- | --- |
| `/menu/stream` | `changed` | `CatalogChanged {scope,id,occurredAt}`. `scope`는 `MENU` 또는 `CATEGORY`. 해당 목록·상세·인기 메뉴를 다시 읽고, 카테고리 변경이면 카테고리 목록도 갱신한다. 순서 변경은 대상 카테고리 ID로 알린다. |
| `/users/orders/stream`, 주문별 `/stream`, `/manager/orders/stream` | `order-changed` | `OrderChanged {orderId,orderNo,status,version,occurredAt}`. 회원 이력은 본인의 모든 주문, 회원·키오스크 주문과 영수증은 해당 주문, 직원 보드는 전체 주문의 변경을 구독한다. 변경은 트랜잭션 커밋 이후에 전달한다. |

주문·카탈로그 변경 이벤트는 트랜잭션 커밋 후 같은 Spring 인스턴스의 구독자에게 전달한다. 미디어 타입은 `text/event-stream`이고, 이벤트 프레임의 `data`에는 DTO가 들어간다. 최초 진입과 재연결 시 조회 API로 최신 상태를 읽는다. 연결이 끊긴 동안에는 주기적으로 조회한다. 메뉴 변경 이벤트 예시는 다음과 같다.

```text
event: changed
data: {"scope":"MENU","id":"00000000-0000-4000-8000-000000000010","occurredAt":"2026-12-04T05:10:00Z"}

```

## 7. 백업·감사 로그 설정

| 관리자 경로 | 요청 | 성공 시 `data` |
| --- | --- | --- |
| `GET /admin/settings` | 없음 | `OperationsSettings {version,backupIntervalHours,auditActions}` |
| `PUT /admin/settings` | `SettingsUpdate {expectedVersion,backupIntervalHours,auditActions}` | 새 버전의 `OperationsSettings`. 동시 변경 시 409. |
| `GET /admin/backups` | `cursor?, limit?` | `BackupPage`에 `BackupRun {id,status,startedAt,finishedAt}` 목록. 상태는 `RUNNING, SUCCEEDED, FAILED`. 실행 중에는 종료 시각이 null이다. |
| `GET /admin/audit-logs` | `action?, cursor?, limit?` | `AuditPage`에 `AuditEntry {id,occurredAt,action,actorType,actorId,resourceType,resourceId}` 목록. 시스템·비회원처럼 계정이 없는 주체는 `actorId: null`이다. |

요구사항의 기본 백업 주기는 24시간이다. 제안 범위는 1~720시간이며, 서버 스케줄러가 저장된 설정을 읽어 실행한다. `auditActions`는 수집할 이벤트의 중복 없는 전체 목록이다. 허용 값은 `ACCOUNT_MANAGED, CATALOG_CHANGED, ORDER_CREATED, ORDER_STATUS_CHANGED, ORDER_CANCELLED, SETTINGS_CHANGED, BACKUP_COMPLETED, BACKUP_FAILED`다. 감사 응답에는 작업자·대상 식별자와 일시를 제공하고 비밀번호·세션 토큰·알림 수신 전화번호는 넣지 않는다.

## 8. 기존 FE·BE와 연결할 때 달라지는 점

| 기존 호출·표현 | 적용할 계약 |
| --- | --- |
| 메뉴 목록·인기·상세 | `userapp`과 `my-app`은 Spring의 단수형 `/menu`를 사용한다. 세션 없이 목록과 인기 메뉴를 읽고, 상세에서 `optionGroups[].items[]`와 각 단계의 이미지 URL을 받는다. |
| 카테고리 엔티티의 상위 카테고리 참조, FE의 숫자 ID 또는 `name` | Spring은 활성 카테고리를 `Category {id,categoryName,parentId}`로 반환하고 `userapp`은 문자열 UUID를 목록 필터에 사용한다. |
| Spring 관리자 메뉴·카테고리 쓰기 경로와 Next 프록시의 접두어 차이 | 관리자 카탈로그를 `/api/admin/… → /app/admin/…` 아래에 둔다. Spring의 관리자 계정 관리와 같은 접두어다. |
| 고객 FE의 공통 주문 주소와 호출번호 기반 경로 | `userapp`은 `POST /api/users/orders` 승인 후 `/order/{orderId}`로 이동한다. 영수증은 주문 UUID로 다시 조회하고 호출번호는 화면에 표시한다. |
| 예전 FE 주문의 단일 `totalAmount`·`optionSummary` | 회원 주문은 견적의 `quoteId`를 보내 확정한다. 영수증의 `items[].selectedOptions[]`, 수량, 정가·판매가는 결제 시점에 저장한 값을 사용한다. |
| 직원 FE의 `/api/staff/orders`와 현재 Spring 주문 목록 | FE는 `/api/manager/orders`를 호출한다. BE는 현재 목록을 `KitchenBoard`로 변환하고 조리에 필요한 옵션을 함께 반환한다. |
| FE 결제 코드 `CARD, CASH, MOBILE` | 화면 선택지를 `DEBIT_CARD, CREDIT_CARD, MOBILE_PAY`로 맞춘다. 간편결제이면 제공자를 추가한다. |

**호출 실패 시 FE 처리**. HTTP 상태와 `error.code`를 함께 사용한다. 다음 표의 주문·견적 업무 코드는 신규 계약 제안이다. 기존 Spring 인증·CSRF의 오류 코드는 유지한다.

| 상황 | HTTP 상태 · 대표 코드 | FE 처리 |
| --- | --- | --- |
| 잘못된 요청 형식·수량 | 400 · `BAD_REQUEST` | 입력 필드와 허용 범위를 확인한다. |
| 로그인·권한·CSRF 오류 | 401 · `UNAUTHORIZED`, 403 · `FORBIDDEN` / `CSRF_INVALID` | 로그인 화면 또는 권한 안내를 표시한다. CSRF 만료는 토큰을 새로 받아 재전송하고 결제 시도 키를 유지한다. |
| 조회할 주문이 없거나 다른 고객의 주문 | 404 · `NOT_FOUND` | 해당 주문에 접근할 수 없음을 표시한다. |
| 견적 만료·가격 변경·이미 사용한 견적 | 409 · `QUOTE_EXPIRED`, `PRICE_CHANGED`, `QUOTE_CONSUMED` | 최신 견적이나 주문 이력을 확인한 뒤 고객이 재결제를 결정한다. |
| 버전 충돌·불가능한 상태 전이·동일 키에 다른 본문 | 409 · `VERSION_CONFLICT`, `INVALID_STATUS_TRANSITION`, `IDEMPOTENCY_CONFLICT` | 원본을 다시 읽고 이미 처리된 동작을 확인한다. |
| 견적·결제 시 품절·잘못된 옵션·모의 결제 거절 | 422 · `SOLD_OUT`, `INVALID_OPTIONS`, `PAYMENT_DECLINED` | 문제가 된 선택을 수정하거나 결제수단을 다시 선택한다. |
| 이미지가 너무 크거나 미지원 형식 | 413 / 415 | 파일을 다시 선택한다. |

**팀에서 확정할 제안값**은 견적 5분, 한 줄 최대 99개, 인기 메뉴 수동 지정, 접수 단계 취소·전액 환불, 백업 주기 변경 범위다. 이 값들과 신규 경로·업무 오류 코드는 위 버전의 구현 기준안이다. Spring의 현행 동작과 변경·신규 API는 OpenAPI 각 작업의 `x-implementation`에서 확인할 수 있다.
