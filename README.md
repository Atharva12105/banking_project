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

## Concurrent processing

Run the mandatory withdrawal scenario, which creates a dedicated account at ₹10,000 and submits ₹7,000 and ₹5,000 withdrawals at the same time:

```bash
java -jar target/banking-transaction-system-1.0.0-SNAPSHOT.jar --concurrency-demo
```

The scenario account and its transactions are retained in the database for audit. The output reports both outcomes, the final balance, and PASS/FAIL.

Run the 50,000-deposit performance comparison using 1, 5, 10, and 20 workers:

```bash
java -jar target/banking-transaction-system-1.0.0-SNAPSHOT.jar --simulate
```

You can supply a smaller transaction count while developing, for example `--simulate 1000`. The simulator uses a fixed-size `ThreadPoolExecutor`, a bounded queue, and a bounded in-flight submission window. It prints successes, rejections, failures, errors, elapsed time, and transactions per second, then appends the measurements to `performance-results.csv`. Each run writes transactions to the database and adds ₹1 per successful deposit across the three sample accounts.

## Database resources

- `src/main/resources/db/schema.sql` - normalized tables, constraints, and indexes
- `src/main/resources/db/seed.sql` - repeatable sample data
- `src/main/resources/db/reports.sql` - five required reports
- `src/main/resources/db/explain.sql` - three `EXPLAIN (ANALYZE, BUFFERS)` queries
- `docs/sample-logs.log` - sample structured application logs
- `docs/performance-results.md` - benchmark method and results table
- `docs/query-plan-analysis.md` - query-plan observations

## Run automated tests

Integration tests use a dedicated PostgreSQL database and never default to `banking_db`. Create a database such as `banking_test_db`, then set these variables in the terminal:

```bash
export TEST_DB_URL=jdbc:postgresql://localhost:5432/banking_test_db
export TEST_DB_USER=postgres
export TEST_DB_PASSWORD='your_postgres_password'
mvn test
```

The unit tests cover request validation without a database. The PostgreSQL integration tests create uniquely named customer and account rows, exercise the transaction service, then remove their rows. One integration test repeats the simultaneous ₹7,000/₹5,000 withdrawal scenario 20 times.

## Project map

```text
src/main/java/com/example/banking/  Transaction service and domain types
src/main/resources/db/              Schema, seed data, and reports
docs/                               Architecture and design notes
```

## Planned assignment evidence

Remaining assignment evidence includes automated JUnit 5 unit and PostgreSQL integration tests, query-plan notes for three reports, and analysis of the measured performance results.
# banking_project
