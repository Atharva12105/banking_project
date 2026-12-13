# Banking Transaction System

A Java 17 and PostgreSQL transaction processor for deposits, withdrawals, and transfers. This repository is being built in assignment-sized milestones. It currently provides database initialization and terminal commands for transactions; the concurrent workload runner and automated tests are the next implementation steps.

## Stack

- Java 17 and Maven
- PostgreSQL 17
- JDBC with HikariCP
- SLF4J and Logback

## Start PostgreSQL

Install and start PostgreSQL 17 locally, then create a database named `banking_db` and a user with permission to create tables.

The default connection is `jdbc:postgresql://localhost:5432/banking_db`, user `postgres`, password `postgres`. Override it with `DB_URL`, `DB_USER`, and `DB_PASSWORD`. `DB_POOL_SIZE` sets the JDBC connection pool size (default 20).

## Initialize the database

```bash
mvn package
java -jar target/banking-transaction-system-1.0.0-SNAPSHOT.jar --init-db
```

Initialization creates the schema and inserts sample customers and accounts. Both scripts are safe to run again. Sample accounts include `ACC1001` (₹10,000), `ACC1002` (₹2,500), and `ACC2001` (₹5,000).

## Submit a transaction

After initialization, use one of these commands:

```bash
java -jar target/banking-transaction-system-1.0.0-SNAPSHOT.jar --deposit TXN-001 ACC1001 125.00
java -jar target/banking-transaction-system-1.0.0-SNAPSHOT.jar --withdraw TXN-002 ACC1001 75.00
java -jar target/banking-transaction-system-1.0.0-SNAPSHOT.jar --transfer TXN-003 ACC1001 ACC2001 50.00
```

Use a new transaction ID for each request. The service rejects duplicate IDs. A successful result is returned only after commit. Rejected business requests are recorded with a reason, while database failures are rolled back and recorded as failed when the database is available.

The Java API is `TransactionService.process(TransactionRequest)`. For example:

```java
var request = TransactionRequest.transfer(
    "TXN100234", "ACC1001", "ACC2001", new BigDecimal("125.00"));
var result = transactionService.process(request);
```

The service checks for an existing transaction ID before processing, then relies on the unique primary key on `bank_transaction.transaction_id` as the concurrency-safe idempotency barrier. It takes PostgreSQL row locks with `SELECT ... FOR UPDATE` in ascending account-ID order. This serializes updates to shared accounts and provides a consistent lock order for transfers.

## Database resources

- `src/main/resources/db/schema.sql` - normalized tables, constraints, and indexes
- `src/main/resources/db/seed.sql` - repeatable sample data
- `src/main/resources/db/reports.sql` - five required reports

## Project map

```text
src/main/java/com/example/banking/  Transaction service and domain types
src/main/resources/db/              Schema, seed data, and reports
docs/                               Architecture and design notes
```

## Planned assignment evidence

The next milestones are a simulator using a bounded `ExecutorService`, JUnit 5 unit and PostgreSQL integration tests, query-plan notes for three reports, and comparable 50,000-transaction runs at 1, 5, 10, and 20 workers. Those results should be measured and written into `docs/performance-results.md` after the runner exists.
# banking_project
