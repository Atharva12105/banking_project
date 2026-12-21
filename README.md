# Banking Transaction System

A local banking transaction project with a Java 17 and PostgreSQL backend, a REST API, and a React interface. It supports deposits, withdrawals, and transfers, including concurrent processing with database row locks.

## Project layout

```text
backend/                         Maven backend
  src/main/java/com/example/banking/
    config/                      Spring application setup
    controller/                  REST endpoints and API errors
    domain/                      API read models
    dto/                         HTTP request shapes
    repository/                  Database reads
    service/                     Transaction processing
    *.java                       Transaction models and CLI
  src/main/resources/db/         Schema, seed, reports, and query plans
  src/test/java/                 JUnit unit and PostgreSQL integration tests
frontend/                        React + Vite browser application
docs/                            Assignment notes and evidence
performance-results.csv          Simulator measurements
```

## Requirements

- Java 17 and Maven
- PostgreSQL
- Node.js 20.19+ or 22.12+ and npm

## Configure the database

Create a PostgreSQL database named `banking_db` and a user with permission to create tables. The backend defaults to `jdbc:postgresql://localhost:5432/banking_db`, username `postgres`, password `postgres`. Set `DB_URL`, `DB_USER`, and `DB_PASSWORD` in the terminal before running the backend to use different credentials. `DB_POOL_SIZE` defaults to 20.

For example:

```bash
export DB_URL='jdbc:postgresql://localhost:5432/banking_db'
export DB_USER='postgres'
export DB_PASSWORD='your_postgres_password'
```

Initialize the schema and sample accounts from the repository root:

```bash
mvn -f backend/pom.xml package
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --init-db
```

Sample accounts include `ACC1001` (₹10,000), `ACC1002` (₹2,500), and `ACC2001` (₹5,000).

## Run the React app and API

Open two terminals at the repository root. In the first, start the REST API:

```bash
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --server
```

In the second, install the frontend packages and start its local development server:

```bash
cd frontend
npm install
npm run dev
```

Open the local URL printed by Vite (usually `http://localhost:5173`). The interface loads account balances and lets you submit deposits, withdrawals, and transfers. It sends requests to the backend at port 8080 through Vite’s local `/api` proxy.

The API endpoints are:

- `GET /api/accounts` — list accounts and current balances
- `POST /api/transactions` — submit a transaction

Example request body:

```json
{
  "transactionId": "TXN-001",
  "type": "DEPOSIT",
  "amount": 125.00,
  "sourceAccount": null,
  "destinationAccount": "ACC1001"
}
```

## Terminal commands

The original CLI remains available:

```bash
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --deposit TXN-001 ACC1001 125.00
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --withdraw TXN-002 ACC1001 75.00
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --transfer TXN-003 ACC1001 ACC2001 50.00
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --concurrency-demo
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --simulate 1000
```

The transaction service checks transaction IDs for duplicates and relies on the database primary key for concurrency-safe idempotency. It locks account rows in ascending account-ID order with `SELECT ... FOR UPDATE`, validates balances, and commits balance changes and audit records together.

## Run the performance comparison

Use a dedicated performance database because the simulator inserts 50,000 ₹1 deposits for each worker count and increases account balances. Create `banking_perf_db` in pgAdmin, or use `createdb` if it is installed. From the repository root, configure the backend to use it:

```bash
export DB_URL='jdbc:postgresql://localhost:5432/banking_perf_db'
export DB_USER='postgres'
export DB_PASSWORD='your_postgres_password'
mvn -f backend/pom.xml -DskipTests package
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --init-db
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --simulate
```

The default simulator compares 1, 5, 10, and 20 workers, with 50,000 transactions at each setting. It appends the results to `performance-results.csv` in the repository root. Run it from the repository root so the CSV is written there. The `DB_URL`, `DB_USER`, and `DB_PASSWORD` settings apply only to the terminal session where they are exported.

## Tests

Integration tests use a separate PostgreSQL database. Set `TEST_DB_URL`, `TEST_DB_USER`, and `TEST_DB_PASSWORD` before running them. The unit tests validate requests without a database.

```bash
export TEST_DB_URL='jdbc:postgresql://localhost:5432/banking_test_db'
export TEST_DB_USER='postgres'
export TEST_DB_PASSWORD='your_postgres_password'
mvn -f backend/pom.xml test
```

## Assignment evidence

- `backend/src/main/resources/db/schema.sql` — tables, constraints, and indexes
- `backend/src/main/resources/db/seed.sql` — sample customers and accounts
- `backend/src/main/resources/db/reports.sql` — SQL reports
- `backend/src/main/resources/db/explain.sql` — three query plan statements
- `docs/sample-logs.log` — structured log examples
- `docs/performance-results.md` and `performance-results.csv` — benchmark method and measurements
- `docs/query-plan-analysis.md` — query-plan notes
