-- Top 10 accounts by transaction volume
SELECT a.account_id, COUNT(t.transaction_id) AS transaction_count
FROM account a
LEFT JOIN bank_transaction t
  ON t.source_account = a.account_id OR t.destination_account = a.account_id
GROUP BY a.account_id
ORDER BY transaction_count DESC, a.account_id
LIMIT 10;

-- Failed and rejected transactions grouped by reason
SELECT status, COALESCE(reason_code, 'UNSPECIFIED') AS reason_code, COUNT(*) AS transaction_count
FROM bank_transaction
WHERE status IN ('FAILED', 'REJECTED')
GROUP BY status, reason_code
ORDER BY transaction_count DESC;

-- Daily transaction amount by type (successful only)
SELECT DATE(completed_at) AS transaction_date, transaction_type, SUM(amount) AS total_amount
FROM bank_transaction
WHERE status = 'SUCCESS'
GROUP BY DATE(completed_at), transaction_type
ORDER BY transaction_date, transaction_type;

-- Accounts with more than 5 transactions. Change 5 to the threshold you want.
SELECT account_id, COUNT(*) AS transaction_count
FROM (
    SELECT source_account AS account_id FROM bank_transaction WHERE source_account IS NOT NULL
    UNION ALL
    SELECT destination_account AS account_id FROM bank_transaction WHERE destination_account IS NOT NULL
) account_activity
GROUP BY account_id
HAVING COUNT(*) > 5
ORDER BY transaction_count DESC;

-- Complete transaction history for a customer. Change CUST1001 as needed.
SELECT DISTINCT c.customer_id, t.*
FROM customer c
JOIN account a ON a.customer_id = c.customer_id
JOIN bank_transaction t
  ON t.source_account = a.account_id OR t.destination_account = a.account_id
WHERE c.customer_id = 'CUST1001'
ORDER BY t.created_at DESC;
