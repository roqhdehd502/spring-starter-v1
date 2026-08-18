# 인증 (Authentication)

`domain/member` + `global/security`가 담당하는 JWT 기반 stateless 인증. Redis에 refresh token/비밀번호
재설정 코드를 저장하는 것 외에는 서버가 세션 상태를 들고 있지 않다.

## 구성 요소

| 클래스 | 역할 |
|---|---|
| `JwtTokenProvider` | Access/Refresh 토큰 발급·서명 검증 (`io.jsonwebtoken`, HMAC) |
| `JwtAuthenticationFilter` | `Authorization: Bearer <token>` 헤더를 파싱해 `SecurityContext`를 채우는 `OncePerRequestFilter` |
| `RefreshTokenStore` | Redis에 회원당 refresh token 1개를 저장 (`refresh-token:{memberId}`) |
| `PasswordResetCodeStore` | Redis에 비밀번호 재설정 코드/시도 횟수/쿨다운 저장 |
| `MemberPrincipal` | 인증된 요청의 주체 (`record(memberId, role)`) — 컨트롤러에서 `@AuthenticationPrincipal`로 받음 |
| `SecurityConfig` | 라우트별 인가 규칙, CORS, BCrypt 인코더 |

## 토큰

- **서명**: HMAC (`app.jwt.secret`, `JWT_SECRET` 환경변수)
- **Access token**: `subject=memberId`, `claim.role`, `claim.tokenType=ACCESS`. 유효기간
  `app.jwt.access-token-validity-seconds` (기본 1800초 = 30분)
- **Refresh token**: `subject=memberId`, `claim.tokenType=REFRESH` (role 없음). 유효기간
  `app.jwt.refresh-token-validity-seconds` (기본 1209600초 = 14일)
- 회원당 refresh token은 Redis에 **최대 1개**만 유지된다 — 새로 로그인하면 이전 refresh token은 자동으로
  무효화된다(멀티 디바이스 동시 로그인을 지원하지 않는 단일 세션 모델).

## 흐름

### 회원가입 / 로그인 (LOCAL)

1. `POST /api/auth/signup` — 이메일 중복 체크 → `BCryptPasswordEncoder`로 해시 → `Member` 저장 → 토큰 발급
2. `POST /api/auth/login` — 이메일로 조회 → `provider == LOCAL` 확인 → 비밀번호 검증 → 제재 여부 확인 → 토큰 발급

### 소셜 로그인 (OAuth)

`POST /api/auth/oauth/google` / `POST /api/auth/oauth/apple` — 클라이언트가 각 provider SDK로 발급받은
ID 토큰을 그대로 서버에 전달하면, 서버가 `GoogleIdTokenVerifierAdapter` / `AppleIdTokenVerifierAdapter`로
검증해 `providerId`/`email`을 뽑아낸다. Spring의 OAuth2Client 리다이렉트 플로우 대신 이 방식을 쓰는 이유는
모바일 앱(네이티브 SDK가 직접 provider와 통신)에 더 잘 맞기 때문이다.

- 처음 보는 `(provider, providerId)`면 신규 `Member`를 만든다 (`Member.createOAuth`, `passwordHash=null`).
- 이미 그 이메일로 다른 방식(LOCAL 등)으로 가입돼 있으면 가입을 거부한다 (계정 자동 병합 없음).

### Refresh

`POST /api/auth/refresh` — refresh token을 파싱해 `tokenType=REFRESH` 확인 → Redis에 저장된 값과 일치하는지
확인(불일치면 이미 로그아웃되었거나 다른 기기에서 재로그인한 것) → 제재 여부 확인 → 새 access/refresh 토큰
쌍을 발급하고 Redis 값도 교체한다.

### 로그아웃

`POST /api/auth/logout` — Redis에서 해당 회원의 refresh token을 삭제한다. **access token 자체는 무효화하지
않는다** — 이미 발급된 access token은 만료 시각(최대 30분)까지는 계속 유효하다. 즉시 완전 차단이 필요한
경우는 제재(ban)/탈퇴 흐름을 쓴다(아래 참고).

### 비밀번호 재설정 (LOCAL 계정만)

1. `POST /api/auth/password-reset/request` — 이메일 존재 여부와 무관하게 항상 같은 응답(204)을 반환한다
   (이메일 열거 공격 방지). 내부적으로:
   - 쿨다운(60초)을 계정 존재 여부와 무관하게 먼저 검사 — 응답 시간/상태 차이로 이메일 존재 여부가
     드러나지 않게 하기 위함.
   - 계정이 존재하고 `provider == LOCAL`이면 6자리 코드를 생성해 Redis에 10분 TTL로 저장하고 이메일(Gmail
     SMTP)로 발송한다.
2. `POST /api/auth/password-reset/confirm` — 이메일+코드+새 비밀번호. 코드가 5회 이상 틀리면 코드 자체가
   무효화되어 처음부터 다시 요청해야 한다(브루트포스 방지). 성공하면 비밀번호를 바꾸고 기존 refresh
   token을 무효화한다(탈취됐을 수 있는 기존 세션 강제 종료).

### 제재 (ban) / 탈퇴

`JwtAuthenticationFilter`는 access token의 클레임만 신뢰하지 않고, 매 요청마다 `memberId`로 DB를 1건
조회해 아래를 확인한다 — "지금 서비스를 악용 중인 사용자를 막는다"는 제재 기능의 목적상, 아직 만료되지
않은 access token이 있어도 즉시 차단해야 의미가 있기 때문이다.

- `member.isBanned()` (영구 제재 또는 유효한 일시 제재) → `403 ACCOUNT_BANNED`
- `member.isWithdrawn()` → `403 ACCOUNT_WITHDRAWN`

관리자는 `POST /api/admin/users/{userId}/ban` (`permanent=true`면 영구, `false`면 `until`까지 일시)과
`POST /api/admin/users/{userId}/unban`으로 제재를 관리한다. `ADMIN` 계정 자신은 이 API로 제재할 수 없다 —
관리자 콘솔 전체가 잠기는 사고를 막기 위한 안전장치.

## 라우트별 인가 규칙 (`SecurityConfig`)

| 경로 | 접근 |
|---|---|
| `/api/auth/signup`, `/login`, `/oauth/**`, `/refresh`, `/password-reset/**` | 인증 불필요 |
| `/actuator/health`, `/swagger-ui/**`, `/v3/api-docs/**` | 인증 불필요 |
| `/api/admin/**` | `ROLE_ADMIN` |
| 그 외 전체 | 인증 필요 (`Authorization: Bearer <accessToken>`) |

## 새 보호 리소스를 추가할 때

`domain/item/api/ItemController`처럼 `@AuthenticationPrincipal MemberPrincipal principal`을 받아
`principal.memberId()`로 소유권을 검증하면 된다 — 별도 설정 없이 `SecurityConfig`의 기본 규칙(인증 필요)이
적용된다. `ROLE_ADMIN`만 허용하려면 경로를 `/api/admin/**` 아래에 두거나 `SecurityConfig`에 규칙을 추가한다.
