# 아키텍처

## 패키지 구조

```
com.example.springstarter
├── domain/
│   ├── member/          # 인증 도메인
│   │   ├── api/          # @RestController, api/dto/ 요청·응답 DTO
│   │   ├── application/  # @Service — 트랜잭션 경계, 유스케이스
│   │   ├── domain/       # @Entity, Repository 인터페이스, 값 객체/enum
│   │   └── infrastructure/  # 이 도메인 전용 외부 연동 (OAuth ID 토큰 검증 등)
│   └── item/            # CRUD 예시 도메인 — 새 도메인의 기준 구현
│       ├── api/
│       ├── application/
│       └── domain/
├── global/               # 도메인에 속하지 않는 공통 설정/유틸
│   ├── config/            # OpenApiConfig, QuerydslConfig
│   ├── error/             # ErrorResponse, GlobalExceptionHandler, 커스텀 예외
│   ├── jpa/                # BaseEntity, SoftDeleteBaseEntity, CreatedOnlyBaseEntity, JpaAuditingConfig
│   ├── mail/               # MailService (Gmail SMTP)
│   ├── security/           # JWT, Spring Security 설정, 컬럼 암호화 컨버터
│   └── flyway/             # Flyway 콜백
└── infrastructure/        # 여러 도메인이 공유할 수 있는 외부 연동
    └── storage/             # Supabase Storage(S3 호환) 클라이언트
```

**`domain/{name}/infrastructure`와 최상위 `infrastructure/`의 차이**: 한 도메인만 쓰는 외부 연동(예:
Google/Apple ID 토큰 검증은 `member`만 씀)은 그 도메인 안의 `infrastructure/`에, 여러 도메인이 공유할 수
있는 연동(예: 파일 스토리지)은 최상위 `infrastructure/`에 둔다.

## 계층 규칙

- `api` → `application` → `domain` 순으로만 의존한다. `domain`은 `application`/`api`를 모르고,
  `application`은 `api`를 모른다.
- 컨트롤러는 요청 검증(`@Valid`)과 DTO 변환만 하고, 비즈니스 로직은 `application`의 `@Service`에 둔다.
- 엔티티는 불변식을 스스로 지킨다 — 세터 없이 의미 있는 메서드로 상태를 바꾼다 (예: `Item.update(...)`,
  `Member.banPermanently()`). `@NoArgsConstructor(access = PROTECTED)` + 정적 팩토리 메서드(`create`/`createLocal`
  등)로 생성한다.
- 다른 도메인을 참조해야 하면 그 도메인의 `application`(Service) 또는 `domain`(Repository)만 의존하고,
  `api` 패키지는 절대 참조하지 않는다. (`member` 도메인은 현재 다른 도메인을 전혀 참조하지 않는다 — 의존
  방향을 단순하게 유지하기 위해서다.)

## 공통 베이스 엔티티 (`global/jpa`)

| 클래스 | 제공 컬럼 | 쓰는 경우 |
|---|---|---|
| `BaseEntity` | `created_at`, `updated_at` | 생성/수정 시각이 모두 필요한 대부분의 테이블 |
| `SoftDeleteBaseEntity` | `BaseEntity` + `deleted_at` | 소프트 삭제가 필요한 테이블 (예: `items`) |
| `CreatedOnlyBaseEntity` | `created_at`만 | 불변(immutable) 레코드 — 생성 후 절대 수정하지 않는 테이블 |

`created_at`/`updated_at`은 `JpaAuditingConfig`의 `@EnableJpaAuditing`이 자동으로 채운다 (필드 타입은
`OffsetDateTime` — 기본 `DateTimeProvider`는 `LocalDateTime`만 지원해서 커스텀 Bean으로 교체돼 있다).

## 에러 처리

모든 예외는 `global/error/GlobalExceptionHandler`(`@RestControllerAdvice`)를 거쳐 `ErrorResponse(code,
message)` JSON으로 변환된다.

| 예외 | HTTP 상태 | 언제 던지나 |
|---|---|---|
| `IllegalArgumentException` | 400 | 가장 일반적인 "요청이 잘못됨" (존재하지 않는 리소스, 유효하지 않은 입력 등) |
| `MethodArgumentNotValidException` | 400 | `@Valid` DTO 검증 실패 — 직접 던지지 않음, Spring이 자동 발생 |
| `TooManyRequestsException` | 429 | 요청 빈도 제한 (쿨다운 등). 생성 시 `code`를 직접 지정 |
| `ForbiddenException` | 403 | 권한은 있지만(인증됨) 이 동작 자체가 막힌 경우. 생성 시 `code`를 직접 지정 |
| `DataIntegrityViolationException` | 400 | DB `UNIQUE` 제약 위반 (동시 요청 경합 등) — 직접 던지지 않음 |
| 그 외 `Exception` | 500 | catch-all, 로그만 남기고 상세는 노출하지 않음 |

새 도메인에서 "존재하지 않음/잘못된 요청"은 그냥 `IllegalArgumentException`을 던지면 된다 —
`ItemService.getOwned`가 이 패턴이다.

## 새 도메인 추가하기

`domain/item`을 복사해서 시작하는 것을 권장한다.

1. **`domain/{name}/domain/`** — `@Entity` + `BaseEntity`/`SoftDeleteBaseEntity`/`CreatedOnlyBaseEntity` 중
   하나를 상속, 정적 팩토리 메서드로 생성. `JpaRepository<T, UUID>`를 상속하는 Repository 인터페이스.
   동적 검색/정렬이 필요하면 `{Name}QueryRepository` 인터페이스 + `{Name}QueryRepositoryImpl` 구현체를
   추가하고, `global/config/QuerydslConfig`가 제공하는 `JPAQueryFactory` 빈을 주입받아 QueryDSL로 쿼리를
   작성한다 (Spring Data JPA의 `JpaRepository`가 그 인터페이스를 `extends`하도록 연결). `item`은 단순 CRUD라
   QueryDSL 없이 `JpaRepository`의 파생 쿼리 메서드만 쓴다.
2. **`domain/{name}/application/`** — `@Service`, 기본은 `@Transactional(readOnly = true)`이고 쓰기 메서드에만
   개별로 `@Transactional`을 붙인다 (`ItemService` 참고).
3. **`domain/{name}/api/dto/`** — 요청은 `record` + Bean Validation 애너테이션(`@NotBlank` 등), 응답은
   `record` + 엔티티를 받는 정적 팩토리(`from(entity)`).
4. **`domain/{name}/api/`** — `@RestController`, Swagger 애너테이션(`@Tag`, `@Operation`,
   `@SecurityRequirement(name = "bearerAuth")`), 보호된 리소스면 `@AuthenticationPrincipal MemberPrincipal`로
   소유권을 받는다.
5. **DB 마이그레이션** — `database/migarations/V{n}__{description}.sql`에 테이블 추가, RLS도 함께 켠다
   (`docs/db-schema.md` 참고).
6. 관리자 전용 기능이 필요하면 `SecurityConfig`를 건드릴 필요 없이 경로를 `/api/admin/**` 아래에 두면
   `ROLE_ADMIN` 규칙이 자동 적용된다.

## 테스트

- 순수 도메인 로직(`Member`, 앞으로 만들 엔티티)은 Spring 컨텍스트 없는 단위 테스트로 (`MemberTest` 참고).
- `application` 계층은 Mockito로 Repository 등을 목킹 (`MemberServiceTest`, `AuthServiceTest` 참고) — Docker
  없이 바로 실행된다.
- 전체 스프링 컨텍스트 + 실제 Postgres가 필요한 테스트는 `@SpringBootTest` +
  `@Import(TestcontainersConfiguration.class)`를 쓴다 (`BackendApplicationTests` 참고) — 이 경우만 Docker가
  필요하다.
