CREATE TABLE IF NOT EXISTS customer (
    customer_id      VARCHAR(40) PRIMARY KEY,
    full_name        VARCHAR(160) NOT NULL,
    email            VARCHAR(254) UNIQUE,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS account (
    account_id       VARCHAR(40) PRIMARY KEY,
    customer_id      VARCHAR(40) NOT NULL REFERENCES customer(customer_id),
    balance          NUMERIC(19, 2) NOT NULL DEFAULT 0 CHECK (balance >= 0),
    status           VARCHAR(12) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE', 'FROZEN')),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS bank_transaction (
    transaction_id   VARCHAR(80) PRIMARY KEY,
    transaction_type VARCHAR(12) NOT NULL CHECK (transaction_type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER')),
    -- Keep invalid amounts so rejected requests remain auditable.
    amount           NUMERIC(30, 10) NOT NULL,
    source_account   VARCHAR(40) REFERENCES account(account_id),
    destination_account VARCHAR(40) REFERENCES account(account_id),
    status           VARCHAR(12) NOT NULL CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'REJECTED')),
    reason_code      VARCHAR(60),
    reason           VARCHAR(500),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at     TIMESTAMPTZ,
    CHECK (source_account IS NULL OR destination_account IS NULL OR source_account <> destination_account),
    CHECK (status <> 'SUCCESS' OR
        (transaction_type = 'DEPOSIT' AND source_account IS NULL AND destination_account IS NOT NULL)
        OR (transaction_type = 'WITHDRAWAL' AND source_account IS NOT NULL AND destination_account IS NULL)
        OR (transaction_type = 'TRANSFER' AND source_account IS NOT NULL AND destination_account IS NOT NULL))
);

CREATE TABLE IF NOT EXISTS transaction_audit (
    audit_id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transaction_id   VARCHAR(80) NOT NULL REFERENCES bank_transaction(transaction_id),
    event_type       VARCHAR(24) NOT NULL,
    outcome          VARCHAR(12) NOT NULL CHECK (outcome IN ('SUCCESS', 'FAILED', 'REJECTED')),
    account_id       VARCHAR(40) REFERENCES account(account_id),
    thread_name      VARCHAR(120) NOT NULL,
    duration_ms      BIGINT NOT NULL CHECK (duration_ms >= 0),
    details          VARCHAR(500),
    occurred_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS failed_transaction (
    transaction_id   VARCHAR(80) PRIMARY KEY REFERENCES bank_transaction(transaction_id),
    error_category   VARCHAR(60) NOT NULL,
    reason           VARCHAR(500) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_account_customer ON account(customer_id);
CREATE INDEX IF NOT EXISTS idx_transaction_source_created ON bank_transaction(source_account, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_transaction_destination_created ON bank_transaction(destination_account, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_transaction_status_created ON bank_transaction(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_transaction_time ON transaction_audit(transaction_id, occurred_at DESC);
