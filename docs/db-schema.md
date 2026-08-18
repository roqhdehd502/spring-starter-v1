# DB 스키마

PostgreSQL 기준. 마이그레이션 원본은 [`database/migarations/`](../database/migarations/)에 있고, 이 문서는 그
내용을 읽기 쉽게 정리한 것이다 — 실제 스키마가 바뀌면 마이그레이션을 먼저 고치고 이 문서를 동기화한다.

## ERD 개요

```mermaid
erDiagram
    users ||--o{ items : "user_id"
```

`items`는 CRUD 예시 도메인이다. 새 도메인 테이블을 추가할 때도 대부분 이 관계처럼 `users.id`를 참조하는
소유자 기반 테이블이 된다.

## users

인증(`domain/member`)의 기반 테이블. Spring Security의 `User` 타입과 이름이 겹치지 않도록 엔티티는
`Member`로 명명했지만 테이블명은 `users`다.

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| `id` | `UUID` | PK, `gen_random_uuid()` | |
| `email` | `VARCHAR(320)` | `NOT NULL UNIQUE` | 로그인 식별자 |
| `name` | `VARCHAR(50)` | nullable | 옵셔널 표시 이름. `NULL`이면 프론트가 이메일로 대체 표시 |
| `password_hash` | `VARCHAR(255)` | nullable | BCrypt 해시. `provider != LOCAL`이면 `NULL` |
| `provider` | `VARCHAR(20)` | `NOT NULL`, `CHECK IN ('LOCAL','GOOGLE','APPLE')` | |
| `provider_id` | `VARCHAR(255)` | nullable | 소셜 로그인 시 provider가 발급한 사용자 식별자 |
| `role` | `VARCHAR(20)` | `NOT NULL DEFAULT 'USER'`, `CHECK IN ('USER','ADMIN')` | `ADMIN`은 `/api/admin/**` 접근 가능 |
| `plan` | `VARCHAR(20)` | `NOT NULL DEFAULT 'FREE'`, `CHECK IN ('FREE','PRO')` | |
| `pro_expires_at` | `TIMESTAMPTZ` | nullable | 쿠폰/관리자 지급으로 보장된 Pro 만료 시각. 결제 연동이 없는 템플릿 상태에선 관리자 지급(`/api/admin/users/pro-grant`)으로만 채워짐 |
| `temp_ban_until` | `TIMESTAMPTZ` | nullable | 이 시각까지 일시 제재 |
| `permanent_ban` | `BOOLEAN` | `NOT NULL DEFAULT false` | 영구 제재 |
| `withdrawn_at` | `TIMESTAMPTZ` | nullable | `NOT NULL`이면 탈퇴 상태 (로그인 차단) |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT now()` | JPA Auditing(`BaseEntity`)이 채움 |

**제약**
- `UNIQUE (email)`
- `UNIQUE (provider, provider_id)` — 같은 provider의 같은 외부 계정으로 중복 가입 방지

**소프트 삭제 없음** — 탈퇴는 `withdrawn_at` + `Member#withdraw()`가 이메일/비밀번호/provider_id를
익명화하는 방식이다(다른 테이블이 `user_id`로 FK 참조하므로 하드 삭제 불가).

## items

CRUD 예시 도메인(`domain/item`)의 테이블. 새 도메인을 만들 때 이 구조를 그대로 본뜨면 된다.

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| `id` | `UUID` | PK, `gen_random_uuid()` | |
| `user_id` | `UUID` | `NOT NULL REFERENCES users(id)` | 소유자 |
| `title` | `VARCHAR(255)` | `NOT NULL` | |
| `description` | `TEXT` | nullable | |
| `deleted_at` | `TIMESTAMPTZ` | nullable | 소프트 삭제 (`SoftDeleteBaseEntity`) |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT now()` | |

**인덱스**: `idx_items_user_id (user_id)` — 소유자 기준 목록 조회(`ItemRepository#findAllByUserIdAndDeletedAtIsNull`)를 위함.

**소프트 삭제** — `deleted_at IS NULL`이 "살아있는 행"이다. 조회 쿼리는 항상 이 조건을 함께 건다
(`findByIdAndUserIdAndDeletedAtIsNull` 등). 하드 삭제(`DELETE`)는 쓰지 않는다.

## Row Level Security (RLS)

`V2__enable_row_level_security.sql`이 모든 테이블에 `ENABLE ROW LEVEL SECURITY`만 걸고 정책(POLICY)은
하나도 만들지 않는다. 이유:

- 이 백엔드(Spring Boot)는 테이블 소유자 권한으로 JDBC 직접 연결한다 — PostgreSQL은 기본적으로 소유자에게
  RLS를 적용하지 않으므로 애플리케이션 쪽 동작에는 아무 영향이 없다.
- Supabase처럼 PostgREST 기반 Data API를 자동 노출하는 환경에서는, RLS가 꺼진 테이블이 `anon`/`authenticated`
  키만으로 외부에서 직접 읽고 쓸 수 있는 상태가 된다. RLS를 켜고 정책을 비워두면 그 경로가 완전히 막힌다.
- 순수 로컬 Postgres(Data API 없음)에서는 이 설정이 사실상 아무 효과가 없지만, 걸어둬도 무해하다.

새 테이블을 추가하면 같은 방식으로 `ALTER TABLE <table> ENABLE ROW LEVEL SECURITY;`를 마이그레이션에
포함시킨다. Supabase의 Data API를 실제로 쓸 계획이 있을 때만 별도 정책(POLICY)을 추가하면 된다.

## 컬럼 암호화

`global/security/EncryptedStringConverter`가 AES-256-GCM 기반 `AttributeConverter<String, String>`을
제공한다. 현재는 어떤 컬럼도 사용하지 않지만, 민감한 텍스트 컬럼이 생기면 엔티티 필드에
`@Convert(converter = EncryptedStringConverter.class)`를 붙여 적용한다. 암호문은 유효한 JSON이 아니므로
대응 컬럼 타입은 `JSONB`가 아닌 `TEXT`여야 한다. 키는 `DATA_ENCRYPTION_KEY` 환경변수(Base64, 32바이트)로
주입된다.

## 마이그레이션 규칙

- Flyway, 파일 위치는 `database/migarations/V{n}__{description}.sql` (버전 번호는 항상 증가, 파일명 오타
  `migarations`는 기존 프로젝트 관례를 그대로 유지한 것 — 새로 만들 때도 이 디렉토리명을 따른다).
- 적용/조회는 `./database/scripts/migrate.sh` (인자 없음: 전체 적용, `info`: 상태 조회, 숫자: 해당 버전까지).
- 이미 적용된 마이그레이션 파일의 내용은 수정하지 않는다 — Flyway가 체크섬으로 검증하므로, 수정하면 다른
  환경에서 `Migration checksum mismatch`로 막힌다. 스키마를 바꿔야 하면 새 버전 파일을 추가한다.
- `flyway_schema_history` 테이블 자체에 RLS를 켜는 처리는 일반 마이그레이션이 아니라
  `global/flyway/EnableFlywaySchemaHistoryRlsCallback`(`afterMigrate` 콜백)에서 한다 — 마이그레이션 트랜잭션
  안에서 같은 히스토리 테이블을 다루면 self-deadlock이 나기 때문이다.
