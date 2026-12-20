# SQL query-plan analysis

Run the statements in `src/main/resources/db/explain.sql` after the performance workload. For example:

```bash
psql -U postgres -d banking_perf_db -f src/main/resources/db/explain.sql
```

They use `EXPLAIN (ANALYZE, BUFFERS)`, which executes each query and reports actual row counts, elapsed time, and buffer activity.

Record the actual plan for each query and note whether PostgreSQL uses the account and transaction indexes declared in `schema.sql`. A sequential scan can be reasonable for a small table; explain the plan using the actual table size and row distribution rather than assuming every index should be used.

| Query | Plan and observed indexes | Execution time / buffers | Observation |
|---|---|---|---|
| Top 10 accounts by transaction volume | Pending run | Pending run | Pending run |
| Failed/rejected transactions by reason | Pending run | Pending run | Pending run |
| Customer transaction history | Pending run | Pending run | Pending run |

No query-plan measurements have been collected in this workspace yet. Add the actual `EXPLAIN` output and observations after running the dedicated performance database workload.
