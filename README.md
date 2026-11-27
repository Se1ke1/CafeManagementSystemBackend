# 카페 관리 시스템 서버

고객용 주문 화면과 직원용 관리 화면이 하나의 Spring Boot 서버를 사용합니다. 팀 개발 데이터는 AWS RDS for MySQL에 저장합니다. 계정 발급 전에도 로컬 프로필로 두 화면과 API 연결을 확인할 수 있습니다.

| 구성 | 개발 주소 | 역할 |
| --- | --- | --- |
| 고객용 Next.js · `userapp` | http://localhost:3000 | 고객 주문 화면 |
| 직원용 Next.js · `staffapp` | http://localhost:3001 | 직원 관리 화면 |
| Spring Boot · Java 17 | http://localhost:18080 | 두 앱의 API와 JPA 저장소 |

## 로컬에서 세 서비스 실행

1. JDK 17을 설치하고 `JAVA_HOME`을 JDK 설치 경로로 설정합니다. 서버 저장소 루트에서 실행합니다. macOS와 Linux에서는 `./gradlew bootRun`을 사용합니다.

   ```powershell
   .\gradlew.bat bootRun
   ```

2. Node.js 24 LTS와 npm을 준비합니다. 별도 프론트 저장소의 `userapp`과 `staffapp`에서 터미널을 하나씩 열고 아래 명령을 각각 실행합니다.

   ```powershell
   npm ci
   npm run dev
   ```

3. [고객 앱 상태](http://localhost:3000/api/health)와 [직원 앱 상태](http://localhost:3001/api/health)를 엽니다. 두 응답의 `status` 값이 `UP`이면 각 Next.js 서버를 거쳐 Spring Boot와 데이터베이스까지 연결된 것입니다. 백엔드만 점검할 때는 [서버 상태](http://localhost:18080/actuator/health)를 엽니다.

기본 `local` 프로필은 MySQL 호환 모드의 H2를 메모리에 생성합니다. 서버를 종료하면 데이터가 사라집니다. 프론트는 같은 출처의 `/api/*`로 요청하고 Next.js가 이를 Spring의 `/app/*`로 전달합니다. `/api/health`는 `/actuator/health`로 연결됩니다.

서버 포트를 바꾸려면 실행 전 `SERVER_PORT` 환경 변수를 설정합니다. 두 앱의 각 `.env.local`에 `BACKEND_URL`을 새 주소로 지정하고 Next.js를 다시 시작합니다.

## 팀 RDS에 연결

1. AWS에서 RDS for MySQL 인스턴스를 준비하고 초기 데이터베이스 이름을 `cafemanagement`로 지정합니다. 서울 리전에 새로 구성한다면 개발용 예시는 MySQL 8.4 LTS, Single-AZ, 자동 백업 보존 7일입니다. 백업 보존 기간이 양수이면 RDS가 매일 백업합니다. [RDS 인스턴스 설정](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_CreateDBInstance.Settings.html) · [RDS 자동 백업](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_WorkingWithAutomatedBackups.html)
2. 서버에서 RDS 엔드포인트로 TCP 3306 연결이 가능해야 합니다. 사설 RDS라면 개발 PC에서 VPC로 가는 VPN 등 네트워크 경로를 사용합니다. 같은 VPC에 서버를 두면 보안 그룹 인바운드 소스로 서버 보안 그룹을 지정할 수 있습니다. 개발 PC에서 퍼블릭 RDS로 직접 연결할 경우에는 접속할 공인 IP만 `/32`로 허용합니다. [RDS 보안 그룹](https://docs.aws.amazon.com/AmazonRDS/latest/gettingstartedguide/security-groups.html)
3. DB 관리자가 TLS로 접속해 `cafemanagement` 스키마를 선택하고 [db/init.sql](db/init.sql)을 한 번 실행합니다. 이 SQL은 기존 JPA의 `User`와 `Manager`가 공유하는 테이블을 만듭니다. 애플리케이션 계정에는 이 스키마의 `SELECT`, `INSERT`, `UPDATE`, `DELETE` 권한을 부여합니다. 서버는 시작 시 엔티티와 테이블의 매핑을 검증합니다.
4. 서버 저장소 루트의 PowerShell에서 RDS CA를 가져오고 개인 설정 파일을 준비합니다. DB가 다른 리전에 있으면 스크립트에 `-Region 리전코드`를 추가합니다. [AWS 리전별 인증서](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/UsingWithRDS.SSL.html)

   ```powershell
   .\scripts\Initialize-RdsTrustStore.ps1
   if (!(Test-Path .env)) { Copy-Item .env.example .env }
   ```

5. `.env`에 `DB_HOST`(RDS 콘솔의 엔드포인트 호스트명), `DB_USERNAME`, `DB_PASSWORD`를 채웁니다. `DB_PORT`와 `DB_NAME`은 팀 설정에 맞춥니다. `DB_TRUSTSTORE_URL`과 `DB_TRUSTSTORE_PASSWORD`의 예시 값은 스크립트가 생성한 공개 CA 저장소에 대응합니다. JDBC는 `VERIFY_IDENTITY`로 인증서와 호스트명을 모두 확인합니다. 비밀번호는 따옴표 없이 입력하며, Java properties 문법에서 역슬래시 하나는 `\\`로 적습니다. 같은 이름의 프로세스 환경 변수도 사용할 수 있습니다.
6. 기본 프로필로 실행 중인 서버를 종료하고 다음 명령을 실행합니다. 위의 두 앱 상태가 모두 `UP`이면 두 앱이 RDS를 사용하는 서버에 연결된 것입니다.

   ```powershell
   .\gradlew.bat bootRun --args="--spring.profiles.active=rds"
   ```

## 빌드 확인

서버 저장소 루트에서 `.\gradlew.bat build`를 실행합니다. 프론트는 각 앱 폴더에서 `npm run lint`와 `npm run build`를 실행합니다. Spring 테스트는 로컬 DB를 사용하므로 팀 RDS 접속 정보 없이 실행할 수 있습니다.
