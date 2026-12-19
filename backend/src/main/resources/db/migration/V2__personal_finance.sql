-- VaultCore Phase 1: Personal Finance and Her Financial Journey
-- Additive migration: ledger semantics, balances and transfer idempotency stay unchanged.

ALTER TABLE ledger_transactions
    ADD COLUMN category VARCHAR(30) NOT NULL DEFAULT 'UNCATEGORIZED',
    ADD COLUMN recurring BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE budgets (
    id            UUID PRIMARY KEY,
    user_id       UUID           NOT NULL REFERENCES users (id),
    category      VARCHAR(30)    NOT NULL,
    monthly_limit NUMERIC(19, 2) NOT NULL CHECK (monthly_limit > 0),
    currency      VARCHAR(3)     NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL,
    updated_at    TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_budgets_user_category_currency UNIQUE (user_id, category, currency)
);

CREATE INDEX idx_budgets_user ON budgets (user_id);

CREATE TABLE savings_goals (
    id             UUID PRIMARY KEY,
    user_id        UUID           NOT NULL REFERENCES users (id),
    title          VARCHAR(120)   NOT NULL,
    target_amount  NUMERIC(19, 2) NOT NULL CHECK (target_amount > 0),
    current_amount NUMERIC(19, 2) NOT NULL DEFAULT 0 CHECK (current_amount >= 0),
    currency       VARCHAR(3)     NOT NULL,
    target_date    DATE           NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL,
    updated_at     TIMESTAMPTZ    NOT NULL
);

CREATE INDEX idx_savings_goals_user ON savings_goals (user_id);

CREATE TABLE user_progress (
    id             UUID PRIMARY KEY,
    user_id        UUID        NOT NULL UNIQUE REFERENCES users (id),
    xp             INTEGER     NOT NULL DEFAULT 0 CHECK (xp >= 0),
    level          INTEGER     NOT NULL DEFAULT 1 CHECK (level >= 1),
    streak_days    INTEGER     NOT NULL DEFAULT 0 CHECK (streak_days >= 0),
    last_quiz_date DATE,
    created_at     TIMESTAMPTZ NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL
);
