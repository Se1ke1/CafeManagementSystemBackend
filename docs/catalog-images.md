# 카탈로그 이미지 저장소 연결하기

## 언제

staffapp에서 메뉴, 옵션 그룹, 선택지 사진을 등록하거나 교체할 때 사용한다. Spring이 비공개 S3 버킷에 쓰고, 고객 브라우저는 CloudFront HTTPS 주소로 이미지를 읽는다. CloudFront는 OAC(원본 액세스 제어)로 S3 읽기 요청에 서명한다.

## 필요한 것

- 팀의 이미지 CloudFormation 스택 출력 `ImageBucket`, `ImageRegion`, `PublicBaseUrl`. 기본 리전은 서울(`ap-northeast-2`)이다. [스택 템플릿](../infra/catalog-images.yaml)
- 로컬은 유효한 AWS 프로필 `cafe-rds`, 공용 서버는 서비스에 연결한 IAM 역할을 사용한다. 실행 주체에는 해당 경로의 `s3:PutObject`와 `s3:DeleteObject`, 버킷에 대한 `s3:ListBucket` 권한이 필요하다. 목록 권한은 `s3:prefix` 조건을 해당 경로와 끝의 `/`까지로 제한할 수 있다.
- 기존 팀 DB에는 메뉴 편집에 필요한 옵션 그룹과 선택지의 `display_order` 열이 있어야 한다. Spring 시작 로그에 해당 열 누락이 나오면 [008 옵션 표시 순서 마이그레이션](../db/migrations/008_add_option_display_order.sql)을 적용한다. 이미지는 세 테이블에 있는 기존 URL 열을 사용한다.

팀에서 사용하는 서울 리전 스택 이름은 `cafe-management-catalog-images`다. 버킷은 `cafe-management-catalog-images-imagebucket-edkdzq2k9xtt`이고 CloudFront 기본 주소는 `https://d4z8mu7i7y3sf.cloudfront.net`이다. 스택을 교체하면 다음 명령으로 새 값을 확인한다.

```powershell
aws cloudformation describe-stacks --stack-name cafe-management-catalog-images --region ap-northeast-2 --profile cafe-rds --query "Stacks[0].Outputs" --output table
```

## 순서

1. 서버 루트의 `.env`에 스택 출력을 채운다. 처음 설정할 때는 [.env.example](../.env.example)을 복사한다.

   ```properties
   CAFE_IMAGE_BUCKET=<ImageBucket 출력값>
   CAFE_IMAGE_REGION=ap-northeast-2
   CAFE_IMAGE_PUBLIC_BASE_URL=<PublicBaseUrl 출력값>
   CAFE_IMAGE_PREFIX=catalog/local/minsu
   ```

2. 여러 개발자가 각자 개인 DB를 사용하면 `CAFE_IMAGE_PREFIX=catalog/local/<개발자 영문 이름>`으로 구분한다. 경로를 생략하면 Spring의 `local` 프로필은 `catalog/local`, `rds` 프로필은 `catalog/team`을 사용한다. 개발자 PC에서도 팀 RDS에 메뉴를 저장할 때는 `catalog/team`을 사용한다. DB에는 이 경로를 포함한 전체 URL이 남는다.
3. 로컬 PowerShell에서는 Spring을 실행할 창에서 `$env:AWS_PROFILE = "cafe-rds"`를 설정한다. IntelliJ 실행 구성의 **Environment variables**에도 같은 값을 지정할 수 있다. 실행 환경을 직접 설정하기 어려우면 서버 `.env`에 `CAFE_IMAGE_AWS_PROFILE=cafe-rds`를 넣는다. `local`과 `rds` 프로필 모두 이 파일을 읽는다. 공용 서버에서는 프로필 변수를 비워 두면 AWS SDK 기본 자격 증명 체인이 서비스 IAM 역할을 사용한다.
4. 환경변수를 적용해 Spring을 시작한다. staffapp에서 관리자로 로그인해 **메뉴 이미지**, **옵션 그룹 이미지**, **선택지 이미지** 중 하나에 파일을 선택하고 미리보기를 확인한 뒤 메뉴를 저장한다. JPEG·PNG·WebP 한 장당 5 MiB 이하, 가로×세로 16,000,000픽셀 이하까지 허용한다.

## 됐는지 확인

업로드 성공 응답은 HTTP 201이며 `data.imageUrl`은 `<PublicBaseUrl>/<CAFE_IMAGE_PREFIX>/<UUID>.<확장자>`다. 메뉴 저장 후 고객 앱과 키오스크가 변경 이벤트를 받으면 목록과 열린 옵션창에서 교체한 사진이 바뀐다. 다른 항목의 URL과 사용자가 선택한 옵션은 유지된다.

같은 파일을 다시 올려도 객체마다 새 UUID를 사용한다. 객체의 `Cache-Control`은 `public, max-age=31536000, immutable`이다. 메뉴에 새 URL이 저장되므로 교체 때 CloudFront 캐시 무효화는 필요하지 않다.

## 사용이 끝난 이미지 정리

Spring은 기본 **1시간마다** 해당 DB의 S3 경로를 확인한다. 편집을 취소한 업로드는 올린 시점부터, 카탈로그에서 교체한 사진은 마지막 참조가 빠진 시점부터 **7일**을 보관한다. 유예 기간 중 다시 사용하면 다음에 마지막 참조를 제거할 때부터 새로 7일을 센다. 기능 도입 전에 올린 전용 경로의 사진은 처음으로 미사용을 확인한 시점부터 유예한다.

삭제 직전에 메뉴 대표 이미지, 옵션 그룹 이미지, 선택지 이미지를 모두 확인한다. 품절·숨김 메뉴와 논리 삭제된 행에도 URL이 남아 있으면 보관한다. 삭제가 확정된 URL을 오래 열린 편집창에서 다시 저장하면 HTTP 409를 반환한다. 이때 파일을 다시 선택해 발급된 URL로 저장한다. 정리에 실패한 파일은 다음 검사에서 다시 시도한다. 삭제 확인은 S3 원본을 기준으로 한다. 브라우저와 CloudFront에는 캐시 기간 동안 기존 파일이 남을 수 있다.

기존 MySQL에는 [009 이미지 정리 상태 테이블](../db/migrations/009_add_catalog_image_lifecycle.sql)을 한 번 적용한다. 같은 DB에 쓰는 서버가 여러 대라면 전체 서버에 새 버전을 배포한 뒤 정리를 켠다. 설정은 다음과 같다.

| 설정 | 기본값 | 적용 범위 |
| --- | --- | --- |
| `CAFE_IMAGE_CLEANUP_GRACE` | `7d` | 미사용 파일 보관 시간 |
| `CAFE_IMAGE_CLEANUP_INTERVAL` | `1h` | 기동 후 첫 검사까지의 시간과 검사 사이 간격 |
| `CAFE_IMAGE_CLEANUP_ENABLED` | `true` | `false`로 바꾸면 예약 검사를 중지한다 |
| `CAFE_LOCAL_IMAGE_PREFIX` | `catalog/local` | `local` 프로필 전용 경로. `CAFE_IMAGE_PREFIX`를 설정하면 그 값이 우선한다 |

팀 RDS는 `catalog/team`, 개인 DB는 `catalog/local/<개발자 또는 DB 이름>`처럼 하나의 DB만 소유하는 경로를 사용한다. 전용 경로에서는 바로 아래의 시스템 발급 이미지 파일을 정리한다. 여러 로컬 DB가 함께 쓸 수 있는 기존 `catalog/local`에서는 현재 DB가 직접 올렸다고 기록한 파일만 정리한다. 개인 DB를 초기화한 뒤에도 기존 미사용 파일을 회수하려면 전용 경로를 설정한다. 다른 DB용 사진을 가져올 때는 현재 DB의 관리자 화면에서 파일을 다시 올린다.

## 안 되면

| 응답 또는 증상 | 확인할 내용 |
| --- | --- |
| 400 / 413 / 415 | 각각 빈 파일·손상·파일 수, 크기·픽셀 수, 지원 형식을 확인한다. |
| 401 / 403 | 401은 관리자 로그인을 다시 한다. 403은 권한과 현재 세션의 CSRF 헤더를 확인한다. |
| 503 `IMAGE_STORAGE_UNAVAILABLE` | 버킷·리전·URL·경로, 로컬 프로필 만료, 실행 역할의 대상 경로 쓰기 권한을 확인한다. |
| 201 이후 미리보기에서 읽기 실패 | 반환된 HTTPS 주소와 CloudFront 배포 상태, OAC 및 버킷의 `catalog/*` 읽기 정책을 확인한다. |
