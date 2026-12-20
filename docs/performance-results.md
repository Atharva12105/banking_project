# Performance results

## Workload and method

The simulator runs the same deposit workload at 1, 5, 10, and 20 workers. The default run executes 50,000 deposits per worker count (200,000 total). Each deposit is ₹1 and targets one of the three seeded accounts in round-robin order. The benchmark measures elapsed time from task submission through result collection; transactions per second is total requests divided by that elapsed time. It includes the application's per-transaction logging overhead.

Run against a dedicated local performance database so the benchmark does not increase balances in `banking_db`:

```bash
createdb -U postgres banking_perf_db
export DB_URL=jdbc:postgresql://localhost:5432/banking_perf_db
export DB_USER=postgres
export DB_PASSWORD='your_postgres_password'
mvn -f backend/pom.xml -DskipTests package
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --init-db
java -jar backend/target/banking-transaction-system-1.0.0-SNAPSHOT.jar --simulate
```

The simulator prints results and appends four rows to `performance-results.csv`. Run the four worker-count rounds on the same database and machine, and keep the CSV with the submitted project.

## Pilot measurements

Two 1,000-request pilot runs are already recorded in `performance-results.csv`. All requests succeeded. These small runs verify the measurement path, but they are not the required 50,000-request results.

| Run (UTC) | Workers | Transactions | Success | Rejected | Failed | Errors | Time (s) | TPS |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 2026-12-15 06:05:45 | 1 | 1,000 | 1,000 | 0 | 0 | 0 | 1.071 | 933.71 |
| 2026-12-15 06:05:45 | 5 | 1,000 | 1,000 | 0 | 0 | 0 | 0.474 | 2,109.70 |
| 2026-12-15 06:05:45 | 10 | 1,000 | 1,000 | 0 | 0 | 0 | 0.309 | 3,236.25 |
| 2026-12-15 06:05:45 | 20 | 1,000 | 1,000 | 0 | 0 | 0 | 0.459 | 2,178.65 |
| 2026-12-15 16:40:29 | 1 | 1,000 | 1,000 | 0 | 0 | 0 | 1.190 | 840.34 |
| 2026-12-15 16:40:29 | 5 | 1,000 | 1,000 | 0 | 0 | 0 | 0.678 | 1,474.93 |
| 2026-12-15 16:40:29 | 10 | 1,000 | 1,000 | 0 | 0 | 0 | 1.153 | 867.30 |
| 2026-12-15 16:40:29 | 20 | 1,000 | 1,000 | 0 | 0 | 0 | 0.509 | 1,964.64 |

The pilot results vary substantially between runs, especially at 10 workers. Use the required 50,000-request workload for conclusions; the current sample is too small to explain scaling reliably.

## Required 50,000-request measurements

Measured on 2026-12-20. Each configuration processed 50,000 requests, and all requests succeeded:

| Workers | Transactions | Success | Rejected | Failed | Errors | Time (s) | TPS |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 50,000 | 50,000 | 0 | 0 | 0 | 24.642 | 2,029.06 |
| 5 | 50,000 | 50,000 | 0 | 0 | 0 | 11.052 | 4,524.07 |
| 10 | 50,000 | 50,000 | 0 | 0 | 0 | 10.638 | 4,700.13 |
| 20 | 50,000 | 50,000 | 0 | 0 | 0 | 11.441 | 4,370.25 |


