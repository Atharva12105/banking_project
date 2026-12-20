# SQL query-plan analysis

Run the statements in `backend/src/main/resources/db/explain.sql` after the performance workload. For example:

```bash
psql -U postgres -d banking_perf_db -f backend/src/main/resources/db/explain.sql
```

They use `EXPLAIN (ANALYZE, BUFFERS)`, which executes each query and reports actual row counts, elapsed time, and buffer activity.

Record the actual plan for each query and note whether PostgreSQL uses the account and transaction indexes declared in `schema.sql`. A sequential scan can be reasonable for a small table; explain the plan using the actual table size and row distribution rather than assuming every index should be used.

| Query | Plan and observed indexes | Execution time / buffers | Observation |
|---|---|---|---|
| Top 10 accounts by transaction volume | Pending run | Pending run | Pending run |
| Failed/rejected transactions by reason | Pending run | Pending run | Pending run |
| Customer transaction history | `customer_pkey` index-only scan; `idx_account_customer` bitmap index scan; parallel sequential scan on `bank_transaction`; no source/destination transaction index used | 204.356 ms execution; 0.462 ms planning; 3,940 shared buffer hits; 2,208 temp blocks read and 2,213 written | PostgreSQL found the customer's accounts using indexes, but scanned all 200,005 transactions because the join tests source OR destination account. It removed 266,670 rows in the join filter and used an external merge sort spilling to disk (about 5–7.5 MB per worker). The customer account lookup is efficient; the transaction scan, OR join, and disk sort dominate this plan. |

The customer-history plan above was captured against the performance database after the simulator workload. The top-10 account-volume and failed/rejected-by-reason plans still need to be run and recorded.
