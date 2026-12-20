-- Run these after loading the performance database with the simulator.
-- Each EXPLAIN ANALYZE executes the query as well as reporting its plan.

-- 1. Top 10 accounts by transaction volume
EXPLAIN (ANALYZE, BUFFERS)
SELECT a.account_id, COUNT(t.transaction_id) AS transaction_count
FROM account a
LEFT JOIN bank_transaction t
  ON t.source_account = a.account_id OR t.destination_account = a.account_id
GROUP BY a.account_id
ORDER BY transaction_count DESC, a.account_id
LIMIT 10;

-- 2. Failed and rejected transactions grouped by reason
EXPLAIN (ANALYZE, BUFFERS)
SELECT status, COALESCE(reason_code, 'UNSPECIFIED') AS reason_code, COUNT(*) AS transaction_count
FROM bank_transaction
WHERE status IN ('FAILED', 'REJECTED')
GROUP BY status, reason_code
ORDER BY transaction_count DESC;

-- 3. Complete transaction history for the seeded customer CUST1001
EXPLAIN (ANALYZE, BUFFERS)
SELECT DISTINCT c.customer_id, t.*
FROM customer c
JOIN account a ON a.customer_id = c.customer_id
JOIN bank_transaction t
  ON t.source_account = a.account_id OR t.destination_account = a.account_id
WHERE c.customer_id = 'CUST1001'
ORDER BY t.created_at DESC;
