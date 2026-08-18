-- 템플릿 기본 스키마: 인증(users) + CRUD 예시(items).
-- gen_random_uuid()는 PostgreSQL 13 미만에서 pgcrypto 확장이 필요해 명시적으로 활성화한다 (Supabase는 대체로 이미 활성화되어 있으나 idempotent라 안전).
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- =========================================================
-- users
-- =========================================================
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email           VARCHAR(320) NOT NULL UNIQUE,
    name            VARCHAR(50),
    password_hash   VARCHAR(255),
    provider        VARCHAR(20)  NOT NULL CHECK (provider IN ('LOCAL', 'GOOGLE', 'APPLE')),
    provider_id     VARCHAR(255),
    role            VARCHAR(20)  NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'ADMIN')),
    plan            VARCHAR(20)  NOT NULL DEFAULT 'FREE' CHECK (plan IN ('FREE', 'PRO')),
    pro_expires_at  TIMESTAMPTZ,
    temp_ban_until  TIMESTAMPTZ,
    permanent_ban   BOOLEAN      NOT NULL DEFAULT false,
    withdrawn_at    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (provider, provider_id)
);

-- =========================================================
-- items — CRUD 예시 도메인. 소유자(user)별로 격리되어 조회/수정/삭제된다.
-- =========================================================
CREATE TABLE items (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users (id),
    title       VARCHAR(255) NOT NULL,
    description TEXT,
    deleted_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_items_user_id ON items (user_id);
