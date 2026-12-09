# 카페 관리 시스템 서버

고객용 주문 화면, 매장 키오스크, 직원용 관리 화면이 하나의 Spring Boot 서버를 사용합니다. 팀 개발 데이터는 AWS RDS for MySQL에 저장합니다. 로컬 프로필로도 세 앱의 API 연결을 확인할 수 있습니다.

| 구성 | 개발 주소 | 역할 |
| --- | --- | --- |
| 고객용 Next.js · `userapp` | http://localhost:3000 | 고객 주문 화면 |
| 직원용 Next.js · `staffapp` | http://localhost:3001 | 직원 주문 보드, 관리자 메뉴 편집 |
| 키오스크 Next.js · `my-app` | http://127.0.0.1:3002 | 매장 회원·비회원 주문 및 영수증 |
| Spring Boot · Java 17 | http://localhost:18080 | 세 앱의 API와 JPA 저장소 |

고객·키오스크·직원 화면을 구현할 때는 [BE·FE 인터페이스 DTO 설계서](docs/api-dto-contract.md)와 [OpenAPI 명세](docs/api-contract.openapi.yaml)를 함께 사용합니다. 각 API의 현재 구현 여부도 명세에 표시했습니다.

관리자 메뉴 사진은 로컬과 팀 공용 서버 모두 AWS S3에 저장하고 CloudFront로 제공합니다. Spring 실행 환경에 버킷, 공개 URL, DB 용도에 따른 저장 경로를 지정합니다. [카탈로그 이미지 저장소 연결하기](docs/catalog-images.md)

## 로컬 실행

1. JDK 17을 설치하고 `JAVA_HOME`을 JDK 설치 경로로 설정합니다. 기본 프로필은 `rds`입니다. 처음 실행한다면 아래 [팀 RDS 연결](#팀-rds에-연결) 절에서 서버 저장소 루트의 `.env`와 인증서를 준비한 뒤 같은 디렉터리에서 실행합니다. macOS와 Linux에서는 `./gradlew bootRun`을 사용합니다.

   ```powershell
   .\gradlew.bat bootRun
   ```

2. Node.js 24 LTS와 npm을 준비합니다. 별도 프론트 저장소의 `userapp`, `staffapp`, `my-app`에서 사용할 앱마다 터미널을 열고 아래 명령을 실행합니다.

   ```powershell
   npm ci
   npm run dev
   ```

3. [고객 앱 상태](http://localhost:3000/api/health)와 [직원 앱 상태](http://localhost:3001/api/health)를 엽니다. `data.status`가 `UP`이면 해당 Next.js 서버가 Spring Boot의 상태 응답을 받았습니다. 두 프로필 모두 `UP`을 반환할 수 있습니다. 사용 중인 프로필은 서버 시작 로그에서 확인하고, 팀 RDS 계정 조회까지 점검하려면 직원 앱에서 해당 계정으로 로그인합니다.

IntelliJ IDEA에서는 서버 저장소 루트를 작업 디렉터리로 두고 `CafeManagementSystemApplication`을 실행합니다. 실행 구성의 **Active profiles**를 비워 두면 기본값 `rds`가 적용됩니다. RDS 자격 증명 없이 테스트하려면 이 필드에 `local`을 지정하거나 PowerShell에서 `.\gradlew.bat bootRun --args="--spring.profiles.active=local"`을 실행합니다. `local`은 H2를 메모리에 생성하므로 팀 RDS 계정이 없으며 서버를 종료하면 데이터가 사라집니다.

프론트는 같은 출처의 `/api/*`로 요청하고 Next.js가 이를 Spring의 `/app/*`로 전달합니다. `/api/health`는 [서버 상태](http://localhost:18080/actuator/health)로 연결됩니다.

서버 포트를 바꾸려면 실행 전 `SERVER_PORT` 환경 변수를 설정합니다. 두 앱의 각 `.env.local`에 `BACKEND_URL`을 새 주소로 지정하고 Next.js를 다시 시작합니다.

## Next.js API 클라이언트 응답 규약

서버의 JSON 응답은 [BaseResponse](src/main/java/com/example/cafemanagementsystem/common/entity/BaseResponse.java)를 사용합니다. 두 앱의 API 클라이언트에서 한 번 JSON을 파싱한 뒤 `success`로 분기하고, 화면에는 `data`를 전달합니다.

```ts
type BaseResponse<T> =
  | { success: true; data: T; error: null }
  | { success: false; data: null; error: { code: string; message: string } };
```

| 요청 결과 | HTTP | 응답 예시 |
| --- | --- | --- |
| 게스트의 현재 계정 조회 | 200 | `{"success":true,"data":{"role":"GUEST"},"error":null}` |
| 로그아웃·삭제 완료 | 200 | `{"success":true,"data":null,"error":null}` |
| 로그인 실패 | 401 | `{"success":false,"data":null,"error":{"code":"UNAUTHORIZED","message":"Invalid credentials"}}` |

계정 생성은 201을 반환합니다. 실패 시에는 HTTP 상태와 `error.code`로 처리 방식을 정할 수 있습니다. 예를 들어 403 중 `CSRF_INVALID`이면 클라이언트가 CSRF 토큰을 다시 받을 수 있고, `FORBIDDEN`이면 해당 작업에 필요한 권한이 없습니다. 데이터가 없는 성공은 `BaseResponse<null>`로 받습니다.

새 컨트롤러에서는 `BaseResponse.success(value)`로 결과를 반환합니다. 도메인 오류는 [BaseExceptionStatus](src/main/java/com/example/cafemanagementsystem/common/entity/BaseExceptionStatus.java)에 HTTP 상태와 공개 메시지를 정의한 뒤 서비스에서 `throw new BaseException(BaseExceptionStatus.CATEGORY_NOT_FOUND);`처럼 사용합니다. 공통 예외 처리기가 이를 HTTP 400과 아래 JSON으로 변환합니다.

```json
{"success":false,"data":null,"error":{"code":"CATEGORY_NOT_FOUND","message":"해당 카테고리가 존재하지 않습니다."}}
```

새 유형은 열거형 이름을 `error.code`로 사용합니다. 기존 클라이언트와 호환해야 하는 유형은 공개 코드를 별도로 지정할 수 있습니다. 예를 들어 `INVALID_CREDENTIALS`의 공개 코드는 `UNAUTHORIZED`입니다. 원인 예외는 `new BaseException(status, cause)`로 보존할 수 있으며, 클라이언트에는 사전 정의한 코드와 메시지만 전달됩니다.

## 계정과 구매 권한

| 요청 주체 | 구매·운영 권한 |
| --- | --- |
| 게스트 (`GUEST`) | 메뉴 조회, 인증된 현장 키오스크에서 주문. 장바구니는 단말에 보관합니다. |
| 일반 고객 (`USER`) | 메뉴 조회, 현장·모바일·웹 주문, 회원 장바구니 사용 |
| 카페 직원 (`EMPLOYEE`) | 주문 목록·상세 조회, 상태 변경, 취소 |
| 카페 관리자 (`ADMIN`) | 직원의 주문 처리 기능 전체, 메뉴 관리, 직원·관리자 계정 등록·수정·삭제 |

로그인에 성공하면 DB에서 확인한 역할을 Spring Security 권한(`ROLE_USER`, `ROLE_EMPLOYEE`, `ROLE_ADMIN`)으로 부여합니다. 게스트 요청에는 `ROLE_GUEST`를 부여합니다. 관리자 계정 관리 컨트롤러는 클래스에 `@PreAuthorize("hasRole('ADMIN')")`을 선언해 모든 메서드를 보호합니다. 직원과 관리자가 함께 사용하는 주문 처리 메서드에는 `@PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")`을 사용합니다. 새 API 경로를 추가할 때는 `AccountSecurityConfiguration`의 URL 접근 규칙에도 등록합니다.

계정 API는 다음과 같습니다. 요청 본문의 `id`는 로그인 아이디이며, 응답의 `data.id`는 계정 관리 URL에 사용하는 UUID입니다.

| 메서드와 경로 | 요청 |
| --- | --- |
| `GET /app/me` | 현재 계정을 조회합니다. 비로그인 요청의 `data.role`은 `GUEST`입니다. |
| `POST /app/users/register` | `id`, `password`, `name`으로 일반 고객 계정을 만듭니다. |
| `POST /app/users/login`, `/app/manager/login`, `/app/admin/login` | 각각 고객·직원·관리자가 `id`, `password`로 로그인합니다. |
| `POST /app/logout` | 로그인 세션을 종료합니다. |
| `GET /app/admin/accounts` | 관리자가 활성 직원·관리자 목록을 조회합니다. `role`로 역할을 고르고, `limit`(기본 20, 최대 100)과 직전 응답의 `nextCursor`를 `cursor`로 보내 다음 페이지를 조회합니다. |
| `POST /app/admin/accounts` | 관리자가 `id`, `password`, `name`, `role`을 보냅니다. 역할 값은 `EMPLOYEE` 또는 `ADMIN`입니다. |
| `PATCH /app/admin/accounts/{id}` | 관리자가 변경할 `name`, `password`를 보냅니다. |
| `DELETE /app/admin/accounts/{id}` | 관리자가 계정을 비활성화합니다. 기존 세션으로도 다음 요청부터 권한을 사용할 수 없습니다. |

클라이언트는 먼저 `GET /app/csrf`를 호출하고, 응답의 `data.headerName`과 `data.token`을 가입·로그인 등 변경 요청의 헤더로 보냅니다. 세션 쿠키를 함께 전송하고 로그인·로그아웃 후에는 토큰을 다시 받습니다.

주문·메뉴 기능을 연결할 때 고객 주문은 `/app/users/orders`, 회원 장바구니는 `/app/users/cart`, 직원 주문 처리는 `/app/manager/orders`, 메뉴 조회는 `/app/menu` 아래의 공개 GET 경로를 사용합니다. 현장 단말 전용 서버는 `POST /app/kiosk/orders`를 전달할 때 `X-Kiosk-Key`를 추가합니다. 백엔드와 단말 전용 서버에 동일한 비밀값을 `CAFE_KIOSK_KEY`로 설정하세요. 이 값은 현장 단말을 식별하므로 공개 웹 프록시나 브라우저 번들에 배포하면 안 됩니다. 키 설정이 비어 있으면 현장 주문 요청을 거부합니다. 직원 주방 보드는 주문 목록을 조회하고 제조 시작·제조 완료·수령 완료·접수 취소를 저장합니다. 기존 DB에는 [주방 상태 마이그레이션](db/migrations/002_add_kitchen_status.sql)을 한 번 적용합니다. 적용 시 기존 주문은 접수 상태와 버전 1로 초기화됩니다.

### 고객 메뉴 조회

`GET /app/menu`는 공개 메뉴를 진열 순으로 반환합니다. `?categoryId=<UUID>`로 카테고리를 선택하고, `GET /app/menu/popular?limit=5`로 인기 메뉴를 조회합니다. `GET /app/menu/{menuId}` 응답에는 상품과 각 옵션 선택지의 정가·판매가가 포함됩니다. 브라우저는 같은 경로의 `/app` 대신 `/api`를 사용합니다.

로컬에서 [예시 카탈로그](db/samples/catalog-local.sql)로 서버를 시작한 뒤 고객 앱의 [메뉴 화면](http://localhost:3000/menu)을 엽니다.

```powershell
.\gradlew.bat bootRun --args="--spring.profiles.active=local --spring.jpa.defer-datasource-initialization=true --spring.sql.init.data-locations=file:./db/samples/catalog-local.sql"
```

기존 MySQL에는 [메뉴 판매·옵션 필드](db/migrations/003_add_catalog_fields.sql)를 한 번 적용합니다. 기존 상품의 기본값은 판매 중, 인기 미지정, 진열 순서 0이며 기존 옵션 그룹은 선택·단일입니다. 과거 초기화 SQL로 만든 DB는 [선택지 외래 키 수정](db/migrations/004_repair_menu_option_item_group.sql)으로 선택지가 속한 그룹을 참조하게 합니다. 신규 DB용 `db/init_full.sql`에는 두 변경 사항이 반영되어 있습니다.

기존 MySQL에서 회원 장바구니를 사용하려면 Spring 기동 전에 [회원 장바구니 마이그레이션](db/migrations/005_add_member_cart.sql)을 적용합니다. 신규 DB용 `db/init_full.sql`에도 장바구니 테이블 세 개가 포함되어 있습니다. 고객 앱은 로그인 시 `GET /app/users/cart`로 복원하고, 옵션·수량을 바꿀 때 `PUT /app/users/cart`로 저장합니다. 금액 확인 화면은 `POST /app/orders/quote`가 반환한 정가와 판매가를 표시합니다.

회원 주문·모의 결제를 사용하려면 기존 MySQL에 [주문·결제 마이그레이션](db/migrations/006_add_member_checkout.sql)까지 순서대로 적용합니다. 신규 DB는 `db/init_full.sql`에 포함되어 있습니다. 로그인한 고객이 금액 확인 화면에서 결제를 승인하면 `POST /app/users/orders`가 견적을 다시 확인하고 해당 장바구니를 비웁니다. 영수증 화면은 `GET /app/users/orders/{orderId}/receipt`로 결제 당시 상품·옵션·수량과 정가·판매가를 읽습니다. 모의 결제가 거절되면 같은 장바구니로 다시 시도할 수 있습니다.

회원은 재로그인 후 **내 주문**에서 이전 주문을 최신순으로 보고 영수증을 다시 열 수 있습니다. 접수 상태의 주문에서 **주문 취소 → 취소 확정**을 누르면 모의 결제 전액이 환불됩니다. 영수증은 원래 금액과 품목을 보존하고 환불 금액과 시각을 표시합니다. 직원이 먼저 제조를 시작했다면 최신 주문 상태를 표시합니다.

## 키오스크 회원·비회원 주문

고객 웹과 키오스크에서 주문할 때 호출번호·문자·카카오 알림톡을 선택합니다. 직원이 제조 완료를 처리하면 호출번호 주문은 열린 고객 화면에 표시되고, 문자와 알림톡은 가상 메시징 API가 선택한 방식으로 주문당 한 번 접수합니다. 기존 MySQL 스키마를 사용하는 환경은 새 Spring 버전을 시작하기 전에 [010 수령 알림 마이그레이션](db/migrations/010_add_simulated_pickup_message.sql)을 적용합니다.

Spring과 `my-app`에 같은 서버 전용 `CAFE_KIOSK_KEY`를 설정합니다. Spring의 `rds` 프로필은 서버의 `.env`에서, 키오스크는 `my-app/.env.local`에서 이 값을 읽습니다. H2에서도 같은 파일을 사용하려면 로컬 실행 인자에 `--spring.config.import=optional:file:./.env[.properties]`를 추가합니다.

기존 MySQL에는 006 다음에 [007_add_kiosk_checkout.sql](db/migrations/007_add_kiosk_checkout.sql)을 적용합니다. 비회원 주문은 단말의 현재 손님 세션에 귀속됩니다. 직원이 제조·수령을 처리하면 단말에 열려 있는 주문 화면과 영수증이 SSE로 갱신됩니다. **처음으로**를 누르면 해당 손님 세션이 종료됩니다.

회원은 언어를 선택한 뒤 **회원 로그인**에서 기존 고객 계정으로 로그인합니다. 현장에서 결제한 주문은 직원 주문 보드와 같은 회원의 userapp **내 주문**에 표시됩니다. 단말 세션을 종료한 후에도 회원은 userapp에서 해당 영수증을 다시 열 수 있습니다.

## 관리자 메뉴 관리

staffapp 로그인 화면에서 **관리자**를 선택하면 메뉴 관리로 이동합니다. 메뉴를 열어 정가·판매가, 옵션 그룹·선택지, 판매 상태를 편집하고 **변경 저장**을 누릅니다. 저장한 변경은 열린 고객 웹과 키오스크의 카탈로그에 전달됩니다. 가격이 바뀐 기존 견적으로 결제하면 `409 PRICE_CHANGED`, 품절된 메뉴의 견적·결제 요청에는 `422 SOLD_OUT`을 반환합니다.

**메뉴 등록**에서 옵션을 포함한 메뉴를 추가하면 해당 카테고리 맨 뒤에 표시됩니다. 카테고리별 목록에서 메뉴를 위아래로 옮긴 후 **진열 순서 저장**을 누르면 두 고객 앱에 반영됩니다. 상세에서 **메뉴 삭제 → 삭제 확정**을 누르면 판매 목록에서 사라지며, 기존 주문의 영수증은 결제 당시 내역을 보존합니다.

기존 MySQL에는 서버를 올리기 전에 [008 옵션 표시 순서 마이그레이션](db/migrations/008_add_option_display_order.sql)을 적용합니다. 기존 그룹과 선택지는 첫 편집까지 원래 순서로 표시됩니다.

## 팀 RDS에 연결

이미 운영 중인 팀 RDS를 사용하면 4단계부터 진행합니다.

1. AWS에서 RDS for MySQL 인스턴스를 준비하고 초기 데이터베이스 이름을 `cafemanagement`로 지정합니다. 서울 리전에 새로 구성한다면 개발용 예시는 MySQL 8.4 LTS, Single-AZ, 자동 백업 보존 7일입니다. 백업 보존 기간이 양수이면 RDS가 매일 백업합니다. [RDS 인스턴스 설정](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_CreateDBInstance.Settings.html) · [RDS 자동 백업](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_WorkingWithAutomatedBackups.html)
2. 서버에서 RDS 엔드포인트로 TCP 3306 연결이 가능해야 합니다. 사설 RDS라면 개발 PC에서 VPC로 가는 VPN 등 네트워크 경로를 사용합니다. 같은 VPC에 서버를 두면 보안 그룹 인바운드 소스로 서버 보안 그룹을 지정할 수 있습니다. 개발 PC에서 퍼블릭 RDS로 직접 연결할 경우에는 접속할 공인 IP만 `/32`로 허용합니다. [RDS 보안 그룹](https://docs.aws.amazon.com/AmazonRDS/latest/gettingstartedguide/security-groups.html)
3. 새 인스턴스에서는 DB 관리자가 애플리케이션 스키마를 준비하고 서버 계정에 해당 스키마의 `SELECT`, `INSERT`, `UPDATE`, `DELETE` 권한을 부여합니다. RDS 프로필은 시작 시 기존 테이블과 엔티티의 매핑을 검증합니다.
4. 서버 저장소 루트의 PowerShell에서 RDS CA를 가져오고 개인 설정 파일을 준비합니다. DB가 다른 리전에 있으면 스크립트에 `-Region 리전코드`를 추가합니다. [AWS 리전별 인증서](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/UsingWithRDS.SSL.html)

   ```powershell
   .\scripts\Initialize-RdsTrustStore.ps1
   if (!(Test-Path .env)) { Copy-Item .env.example .env }
   ```

5. `.env`에 `DB_HOST`(RDS 콘솔의 엔드포인트 호스트명), `DB_USERNAME`, `DB_PASSWORD`를 채웁니다. `DB_PORT`와 `DB_NAME`은 팀 설정에 맞춥니다. `DB_TRUSTSTORE_URL`과 `DB_TRUSTSTORE_PASSWORD`의 예시 값은 스크립트가 생성한 공개 CA 저장소에 대응합니다. JDBC는 `VERIFY_IDENTITY`로 인증서와 호스트명을 모두 확인합니다. 비밀번호는 따옴표 없이 입력하며, Java properties 문법에서 역슬래시 하나는 `\\`로 적습니다. 같은 이름의 프로세스 환경 변수도 사용할 수 있습니다.
6. 서버가 이미 실행 중이면 종료한 뒤 저장소 루트에서 기본 `rds` 프로필로 시작합니다.

   ```powershell
   .\gradlew.bat bootRun
   ```

### 주문 시각

팀 DB의 `DATETIME` 컬럼은 한국 시각(`Asia/Seoul`)으로 읽고 씁니다. RDS 프로필은 JDBC 연결을 열 때마다 MySQL 세션 시간대를 설정하고, Hibernate도 같은 시간대로 주문 시각을 변환합니다. 주문 API의 `createdAt`은 UTC 오프셋 `Z`를 포함하므로 직원 화면에서는 단말 시간대와 관계없이 경과 시간을 계산할 수 있습니다.

SQL 도구에서 직접 주문을 넣을 때도 같은 시간대가 필요합니다. RDS의 DB 파라미터 그룹에서 `time_zone`을 `Asia/Seoul`로 설정하면 새 연결에 적용됩니다. 직접 접속한 세션에서는 다음 쿼리로 현재 설정을 확인하고, UTC라면 주문을 쓰기 전에 `SET SESSION time_zone = 'Asia/Seoul';`을 실행합니다. [AWS RDS 시간대 설정](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/MySQL.Concepts.LocalTimeZone.html)

```sql
SELECT @@global.time_zone, @@session.time_zone, NOW(), UTC_TIMESTAMP();
```

### 최초 관리자 계정

DB 관리자가 최초 관리자 한 명을 등록한 뒤, 해당 관리자로 로그인해 나머지 계정을 등록합니다. 비밀번호의 BCrypt 해시는 로컬에서 생성할 수 있습니다. 예를 들어 Apache `htpasswd -nBC 10 cafe-admin`을 실행해 비밀번호를 입력하고, 출력에서 아이디 다음의 해시만 복사합니다.

아래 SQL의 로그인 아이디·표시 이름·해시를 실제 값으로 바꾸고 초기화한 DB에서 한 번 실행합니다. 로컬 H2에서도 시험하려면 같은 INSERT를 외부 파일에 저장한 뒤 `spring.jpa.defer-datasource-initialization=true`와 `spring.sql.init.data-locations=file:파일경로`를 실행 인자로 전달합니다.

```sql
INSERT INTO cafe_users
    (id, username, active_username, password, name, role, state, created_at, updated_at)
VALUES
    (UUID(), 'cafe-admin', 'cafe-admin', '<BCrypt 해시>', '점주', 'ADMIN', 1,
     CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));
```

## 빌드 확인

서버 저장소 루트에서 `.\gradlew.bat build`를 실행합니다. 프론트는 각 앱 폴더에서 `npm run lint`와 `npm run build`를 실행합니다. Spring 테스트는 로컬 DB를 사용하므로 팀 RDS 접속 정보 없이 실행할 수 있습니다.
