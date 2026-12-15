# Architecture and design notes

## Processing path

```mermaid
flowchart LR
    Input[Simulator or caller] --> Pool[Bounded ExecutorService]
    Pool --> Service[TransactionService]
    Service --> Validate[Validate request and accounts]
    Validate --> Lock[Lock account rows in sorted ID order]
    Lock --> Apply[Apply deposit, withdrawal, or transfer]
    Apply --> Persist[Persist outcome and audit]
    Persist --> DB[(PostgreSQL)]
    Persist --> Commit[Commit]
    Commit --> Result[Return SUCCESS]
```

The simulator submits work through a fixed-size `ThreadPoolExecutor` with a bounded queue. It limits the number of submitted-but-not-yet-completed tasks, so the submitting thread does not become an extra worker. The synchronous transaction service gives each task its own JDBC connection and database transaction.

## Entity relationships

```mermaid
erDiagram
    CUSTOMER ||--o{ ACCOUNT : owns
    ACCOUNT ||--o{ BANK_TRANSACTION : source_or_destination
    BANK_TRANSACTION ||--o{ TRANSACTION_AUDIT : records
    BANK_TRANSACTION ||--o| FAILED_TRANSACTION : explains
    CUSTOMER {
        varchar customer_id PK
        varchar full_name
        varchar email UK
    }
    ACCOUNT {
        varchar account_id PK
        varchar customer_id FK
        numeric balance
        varchar status
    }
    BANK_TRANSACTION {
        varchar transaction_id PK
        varchar transaction_type
        numeric amount
        varchar source_account FK
        varchar destination_account FK
        varchar status
        varchar reason_code
    }
    TRANSACTION_AUDIT {
        bigint audit_id PK
        varchar transaction_id FK
        varchar outcome
        varchar thread_name
        bigint duration_ms
    }
    FAILED_TRANSACTION {
        varchar transaction_id PK,FK
        varchar error_category
        varchar reason
    }
```

## Transaction boundaries and concurrency

For a valid operation, the pending transaction row, account changes, final transaction status, and audit row are written on one connection inside one PostgreSQL transaction. `SUCCESS` is returned only after commit. A business rejection rolls back this attempt and is recorded in a separate transaction, preserving the no-money-moved outcome and its reason.

Pessimistic row locking is used: relevant account rows are selected `FOR UPDATE` in ascending account-ID order. A competing operation must wait before reading the balance. The balance check and update therefore cannot both spend the same funds. The `CHECK (balance >= 0)` constraint is a second database-level guard. Transfers lock both accounts in the same order, reducing deadlock risk.

The `transaction_id` primary key provides the final idempotency barrier. A duplicate ID raises `DuplicateTransactionException`; the original transaction's balance effect is not repeated.

## Index rationale

- `account(customer_id)` supports customer account lookup and customer history reports.
- Source/destination account plus creation time support account history scans.
- `bank_transaction(status, created_at)` supports failed/rejected transaction review.
- `transaction_audit(transaction_id, occurred_at)` supports per-transaction audit lookup.

These are starting indexes. The assignment requires checking query plans against the generated workload and revising this rationale with measured plans.
