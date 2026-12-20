INSERT INTO customer (customer_id, full_name, email) VALUES
    ('CUST1001', 'Aarav Sharma', 'aarav@example.test'),
    ('CUST1002', 'Mira Patel', 'mira@example.test')
ON CONFLICT (customer_id) DO NOTHING;

INSERT INTO account (account_id, customer_id, balance, status) VALUES
    ('ACC1001', 'CUST1001', 10000.00, 'ACTIVE'),
    ('ACC1002', 'CUST1001', 2500.00, 'ACTIVE'),
    ('ACC2001', 'CUST1002', 5000.00, 'ACTIVE')
ON CONFLICT (account_id) DO NOTHING;
