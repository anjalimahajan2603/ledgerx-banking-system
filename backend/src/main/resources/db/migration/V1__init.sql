-- VaultCore initial schema
-- Double-entry ledger: accounts hold no balance column; balances are derived
-- from ledger_entries (CREDIT adds, DEBIT subtracts).

CREATE TABLE users (
    id            UUID PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(255) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL
);

CREATE TABLE accounts (
    id             UUID PRIMARY KEY,
    user_id        UUID         NOT NULL REFERENCES users (id),
    account_number VARCHAR(20)  NOT NULL UNIQUE,
    account_type   VARCHAR(20)  NOT NULL,
    currency       VARCHAR(3)   NOT NULL,
    name           VARCHAR(100) NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_accounts_user ON accounts (user_id);

CREATE TABLE ledger_transactions (
    id              UUID PRIMARY KEY,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    reference       VARCHAR(40)  NOT NULL UNIQUE,
    type            VARCHAR(30)  NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    description     VARCHAR(255) NOT NULL,
    initiated_by    UUID REFERENCES users (id),
    created_at      TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_transactions_created_at ON ledger_transactions (created_at);

CREATE TABLE ledger_entries (
    id             UUID PRIMARY KEY,
    transaction_id UUID           NOT NULL REFERENCES ledger_transactions (id),
    account_id     UUID           NOT NULL REFERENCES accounts (id),
    direction      VARCHAR(10)    NOT NULL,
    amount         NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    currency       VARCHAR(3)     NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL
);

CREATE INDEX idx_entries_account ON ledger_entries (account_id);
CREATE INDEX idx_entries_transaction ON ledger_entries (transaction_id);

CREATE TABLE fraud_alerts (
    id             UUID PRIMARY KEY,
    transaction_id UUID REFERENCES ledger_transactions (id),
    rule_code      VARCHAR(50)  NOT NULL,
    severity       VARCHAR(10)  NOT NULL,
    message        VARCHAR(500) NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    created_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_fraud_alerts_transaction ON fraud_alerts (transaction_id);

CREATE TABLE audit_logs (
    id          UUID PRIMARY KEY,
    actor_email VARCHAR(255),
    action      VARCHAR(100) NOT NULL,
    entity_type VARCHAR(50),
    entity_id   VARCHAR(100),
    details     VARCHAR(1000),
    created_at  TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at);
