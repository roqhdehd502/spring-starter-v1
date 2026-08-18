# spring-starter-v1

JWT/OAuth 인증과 CRUD 예시(`items`)를 갖춘 Spring Boot 백엔드 템플릿. 새 프로젝트를 시작할 때
`domain/item`을 지우고 실제 도메인으로 바꿔치기하는 것을 전제로 구성했다.

## 기술 스택

- **Java 21 / Spring Boot 4.1** (Web MVC, JPA, Validation, Actuator, Mail)
- **Spring Security** — JWT 기반 stateless 인증, `ROLE_ADMIN` 경로 분리
- **PostgreSQL** (로컬 개발은 docker-compose 기본 제공, Supabase 등 관리형으로 교체 가능) + **Flyway** 마이그레이션 + **QueryDSL**
- **Redis** — refresh token / 비밀번호 재설정 코드 저장
- **Supabase Storage (S3 호환)** — `infrastructure/storage`에 클라이언트만 준비되어 있고 아직 어느 도메인도
  사용하지 않음 (필요할 때 붙여 쓰는 용도)
- **springdoc-openapi** — `/swagger-ui.html`
- Google/Apple ID 토큰 검증(OAuth), Gmail SMTP(비밀번호 재설정 메일), AES-256-GCM 컬럼 암호화

## 프로젝트 구조

```
services/src/main/java/com/example/springstarter/
├── domain/
│   ├── member/        # 인증 도메인 — 회원가입/로그인/OAuth/비밀번호 재설정/관리자 기능
│   └── item/           # CRUD 예시 도메인 — 새 도메인을 만들 때 이 구조를 복사해서 시작
├── global/             # 공통 설정 — security, error, jpa(BaseEntity 등), config, mail, flyway
└── infrastructure/     # 외부 연동 — storage(Supabase S3)

database/
├── migarations/        # Flyway 마이그레이션 (V1: users+items 스키마, V2: RLS 활성화)
├── seed-test-accounts.sql
└── scripts/            # migrate.sh, seed-test-accounts.sh 등
```

새 도메인을 추가할 때는 `domain/item`의 `domain / application / api / api/dto` 4단 구조를 그대로 따라간다.
소프트 삭제가 필요하면 `SoftDeleteBaseEntity`, 생성 시각만 필요하면 `CreatedOnlyBaseEntity`, 둘 다 필요 없으면
`BaseEntity`를 상속한다.

## 문서

더 자세한 내용은 [`docs/`](docs/)에 있다.

- [아키텍처](docs/architecture.md) — 패키지 구조, 계층 규칙, 새 도메인 추가하는 법
- [DB 스키마](docs/db-schema.md) — 테이블 정의, 제약조건, RLS, 마이그레이션 규칙
- [인증](docs/authentication.md) — JWT/OAuth/비밀번호 재설정/제재 흐름

## 시작하기

### 1. 환경 변수

```bash
cp services/.env.example services/.env
```

`services/.env`에 최소한 아래 값을 채운다. `DB_*`/`REDIS_*`는 기본값이 그대로 docker-compose 설정과 맞아
떨어지므로 로컬 개발에서는 손댈 필요가 없다.

| 변수 | 설명 |
|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | Postgres 접속 정보. 기본값은 로컬 docker-compose의 `postgres` 서비스 |
| `JWT_SECRET` | 자체 발급 Access/Refresh JWT 서명 키 |
| `DATA_ENCRYPTION_KEY` | 컬럼 암호화 키. `openssl rand -base64 32`로 생성 (32바이트 Base64) |
| `REDIS_HOST` / `REDIS_PORT` | 로컬은 기본값(`localhost:6379`)으로 충분 |

아래는 해당 기능을 쓸 때만 채우면 된다 (비워두면 그 기능만 비활성):

| 변수 | 용도 |
|---|---|
| `GOOGLE_OAUTH_CLIENT_ID` / `GOOGLE_OAUTH_CLIENT_SECRET` | Google 소셜 로그인 |
| `APPLE_OAUTH_CLIENT_ID` / `APPLE_OAUTH_TEAM_ID` / `APPLE_OAUTH_KEY_ID` / `APPLE_OAUTH_PRIVATE_KEY` | Apple 소셜 로그인 |
| `GMAIL_USERNAME` / `GMAIL_APP_PASSWORD` | 비밀번호 재설정 메일 발송 (Google 계정 앱 비밀번호) |
| `SUPABASE_STORAGE_*` | Supabase Storage(S3 호환) 파일 업로드/서명 URL |
| `CORS_ALLOWED_ORIGINS` | 프론트 배포 도메인 (쉼표 구분, 기본값은 로컬 개발 포트) |

`DB_URL`을 Supabase 등 관리형 Postgres로 바꿔서 배포할 수도 있다 — `.env.example` 주석에 pooler URL 형식 안내가
있다.

### 2. Postgres / Redis 실행

```bash
docker compose up -d
```

### 3. 마이그레이션 적용

```bash
./database/scripts/migrate.sh          # 전체 적용
./database/scripts/migrate.sh info     # 적용 상태만 확인
```

### 4. 앱 실행

```bash
cd services
./gradlew bootRun
```

기본 포트는 `8080` (`PORT` 환경변수로 변경 가능). Swagger UI: `http://localhost:8080/swagger-ui.html`

### (선택) 테스트 계정 시드

```bash
./database/scripts/seed-test-accounts.sh
```

`admin@example.test` / `user@example.test` (비밀번호는 스크립트 내 해시 참고) 계정이 각각 ADMIN/USER role로 생성된다.
개발/스테이징 전용 — 운영 DB에서는 실행하지 않는다.

## API 개요

### 인증 (`/api/auth`) — 로그인 불필요

- `POST /api/auth/signup` — 이메일 회원가입
- `POST /api/auth/login` — 이메일 로그인, access/refresh 토큰 발급
- `POST /api/auth/oauth/google`, `POST /api/auth/oauth/apple` — 소셜 로그인
- `POST /api/auth/refresh` — refresh token으로 access token 재발급
- `POST /api/auth/password-reset/request`, `POST /api/auth/password-reset/confirm` — 비밀번호 재설정

### 인증 필요 (`/api/auth`, Bearer 토큰)

- `GET /api/auth/me` / `PATCH /api/auth/me` — 내 정보 조회/이름 변경
- `POST /api/auth/me/verify-password` — 비밀번호 확인
- `POST /api/auth/logout` — refresh token 무효화
- `DELETE /api/auth/me` — 회원 탈퇴 (소프트 삭제 + 개인정보 익명화)

### 관리자 (`/api/admin/users`, `ROLE_ADMIN` 필요)

- `GET /api/admin/users`, `GET /api/admin/users/{userId}` — 사용자 조회
- `POST /api/admin/users/pro-grant` — Pro 플랜 일괄 지급/연장
- `POST /api/admin/users/{userId}/downgrade` — Free로 강제 전환
- `POST /api/admin/users/{userId}/ban`, `POST /api/admin/users/{userId}/unban` — 계정 제재/해제

### CRUD 예시 (`/api/items`, Bearer 토큰) — 새 도메인을 만들 때 참고할 기준 구현

- `POST /api/items` — 생성
- `GET /api/items` — 내 소유 목록 조회 (페이지네이션)
- `GET /api/items/{itemId}` — 상세 조회
- `PATCH /api/items/{itemId}` — 수정
- `DELETE /api/items/{itemId}` — 삭제 (소프트 삭제)

## 테스트

```bash
cd services
./gradlew test
```

`BackendApplicationTests`는 Testcontainers로 실제 Postgres 컨테이너를 띄우므로 Docker가 필요하다. 나머지 도메인
단위 테스트(`MemberTest`, `MemberServiceTest`, `AuthServiceTest`)는 Mockito 기반으로 Docker 없이 바로 실행된다.

## 배포

`services/Dockerfile`은 리포지토리 루트를 빌드 컨텍스트로 사용한다 (`database/migarations`를 이미지에 함께
복사하기 위함).

```bash
docker build -f services/Dockerfile -t spring-starter-v1 .
```

컨테이너는 `PORT` 환경변수(기본 `8080`)를 리스닝한다.
