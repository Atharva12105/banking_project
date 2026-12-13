package com.example.banking;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class TransactionService {
    private static final Logger log = LoggerFactory.getLogger(TransactionService.class);
    private final DataSource dataSource;

    public TransactionService(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
    }

    public TransactionResult process(TransactionRequest request) {
        long started = System.nanoTime();
        try {
            validateRequest(request);
        } catch (BankingException e) {
            if (!canPersistRejectedRequest(request)) throw e;
            return persistTerminalResult(request, TransactionStatus.REJECTED, e.code(), e.getMessage(), started);
        }
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                assertTransactionIdUnused(connection, request.transactionId());
                insertPending(connection, request);
                Map<String, Account> lockedAccounts = lockAccounts(connection, accountIds(request));
                validateAccounts(request, lockedAccounts);
                linkAccounts(connection, request);
                applyOperation(connection, request);
                long durationMs = elapsedMillis(started);
                updateTransactionStatus(connection, request.transactionId(), "SUCCESS", null, null);
                insertAudit(connection, request, "SUCCESS", null, durationMs);
                connection.commit();
                log.info("transactionId={} operation={} accounts={} result=SUCCESS thread={} durationMs={}",
                        request.transactionId(), request.type(), accountLogValue(request), Thread.currentThread().getName(), durationMs);
                return new TransactionResult(request.transactionId(), TransactionStatus.SUCCESS, null, null);
            } catch (DuplicateTransactionException e) {
                rollback(connection, e);
                throw e;
            } catch (BankingException e) {
                rollback(connection, e);
                return persistTerminalResult(request, TransactionStatus.REJECTED, e.code(), e.getMessage(), started);
            } catch (SQLException e) {
                rollback(connection, e);
                if ("23505".equals(e.getSQLState())) {
                    log.warn("transactionId={} operation={} accounts={} result=DUPLICATE thread={} durationMs={}",
                            request.transactionId(), request.type(), accountLogValue(request), Thread.currentThread().getName(), elapsedMillis(started));
                    throw new DuplicateTransactionException(request.transactionId());
                }
                log.error("transactionId={} operation={} accounts={} result=DATABASE_ERROR sqlState={} thread={} durationMs={}",
                        request.transactionId(), request.type(), accountLogValue(request), e.getSQLState(), Thread.currentThread().getName(), elapsedMillis(started), e);
                return persistTerminalResult(request, TransactionStatus.FAILED, "DATABASE_ERROR",
                        "Database error while processing transaction", started);
            }
        } catch (SQLException e) {
            log.error("transactionId={} operation={} accounts={} result=DATABASE_ERROR thread={} durationMs={}",
                    request.transactionId(), request.type(), accountLogValue(request), Thread.currentThread().getName(), elapsedMillis(started), e);
            return persistTerminalResult(request, TransactionStatus.FAILED, "DATABASE_ERROR",
                    "Database unavailable while processing transaction", started);
        }
    }

    private void validateRequest(TransactionRequest request) {
        if (request == null || request.transactionId() == null || request.transactionId().isBlank()
                || request.type() == null || request.amount() == null) {
            throw new InvalidTransactionException("INVALID_REQUEST", "Transaction ID, type, and amount are required");
        }
        if (request.transactionId().length() > 80) {
            throw new InvalidTransactionException("INVALID_TRANSACTION_ID", "Transaction ID exceeds 80 characters");
        }
        if (request.amount().signum() <= 0 || request.amount().scale() > 2 || request.amount().precision() > 19) {
            throw new InvalidTransactionException("INVALID_AMOUNT", "Amount must be positive and fit NUMERIC(19,2)");
        }
        boolean validAccounts = switch (request.type()) {
            case DEPOSIT -> isPresent(request.destinationAccount()) && request.sourceAccount() == null;
            case WITHDRAWAL -> isPresent(request.sourceAccount()) && request.destinationAccount() == null;
            case TRANSFER -> isPresent(request.sourceAccount()) && isPresent(request.destinationAccount())
                    && !request.sourceAccount().equals(request.destinationAccount());
        };
        if (!validAccounts) {
            throw new InvalidTransactionException("INVALID_ACCOUNT_FIELDS", "Account fields do not match transaction type");
        }
    }

    private static boolean canPersistRejectedRequest(TransactionRequest request) {
        return request != null && request.transactionId() != null && !request.transactionId().isBlank()
                && request.transactionId().length() <= 80 && request.type() != null && request.amount() != null
                && request.amount().precision() <= 30 && request.amount().scale() <= 10;
    }

    private static boolean isPresent(String value) {
        return value != null && !value.isBlank() && value.length() <= 40;
    }

    private static List<String> accountIds(TransactionRequest request) {
        List<String> ids = new ArrayList<>();
        if (request.sourceAccount() != null) ids.add(request.sourceAccount());
        if (request.destinationAccount() != null) ids.add(request.destinationAccount());
        return ids.stream().distinct().sorted(Comparator.naturalOrder()).toList();
    }

    private void insertPending(Connection connection, TransactionRequest request) throws SQLException {
        String sql = "INSERT INTO bank_transaction(transaction_id, transaction_type, amount, status) VALUES (?, ?, ?, 'PENDING')";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, request.transactionId());
            statement.setString(2, request.type().name());
            statement.setBigDecimal(3, request.amount());
            statement.executeUpdate();
        }
    }

    private void assertTransactionIdUnused(Connection connection, String transactionId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM bank_transaction WHERE transaction_id = ?")) {
            statement.setString(1, transactionId);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) throw new DuplicateTransactionException(transactionId);
            }
        }
    }

    private Map<String, Account> lockAccounts(Connection connection, List<String> accountIds) throws SQLException {
        Map<String, Account> accounts = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT account_id, balance, status FROM account WHERE account_id = ? FOR UPDATE")) {
            for (String accountId : accountIds) {
                statement.setString(1, accountId);
                try (ResultSet result = statement.executeQuery()) {
                    if (result.next()) {
                        accounts.put(accountId, new Account(result.getBigDecimal("balance"), result.getString("status")));
                    }
                }
            }
        }
        return accounts;
    }

    private void validateAccounts(TransactionRequest request, Map<String, Account> accounts) {
        for (String accountId : accountIds(request)) {
            Account account = accounts.get(accountId);
            if (account == null) throw new AccountNotFoundException(accountId);
            if (!"ACTIVE".equals(account.status())) {
                throw new InvalidTransactionException("ACCOUNT_INACTIVE", "Account is not active: " + accountId);
            }
        }
        if ((request.type() == TransactionType.WITHDRAWAL || request.type() == TransactionType.TRANSFER)
                && accounts.get(request.sourceAccount()).balance().compareTo(request.amount()) < 0) {
            throw new InsufficientBalanceException("Insufficient funds in source account " + request.sourceAccount());
        }
    }

    private void linkAccounts(Connection connection, TransactionRequest request) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE bank_transaction SET source_account = ?, destination_account = ? WHERE transaction_id = ?")) {
            if (request.sourceAccount() == null) statement.setNull(1, Types.VARCHAR);
            else statement.setString(1, request.sourceAccount());
            if (request.destinationAccount() == null) statement.setNull(2, Types.VARCHAR);
            else statement.setString(2, request.destinationAccount());
            statement.setString(3, request.transactionId());
            statement.executeUpdate();
        }
    }

    private void applyOperation(Connection connection, TransactionRequest request) throws SQLException {
        switch (request.type()) {
            case DEPOSIT -> adjustBalance(connection, request.destinationAccount(), request.amount());
            case WITHDRAWAL -> adjustBalance(connection, request.sourceAccount(), request.amount().negate());
            case TRANSFER -> {
                adjustBalance(connection, request.sourceAccount(), request.amount().negate());
                adjustBalance(connection, request.destinationAccount(), request.amount());
            }
        }
    }

    private void adjustBalance(Connection connection, String accountId, BigDecimal delta) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE account SET balance = balance + ? WHERE account_id = ?")) {
            statement.setBigDecimal(1, delta);
            statement.setString(2, accountId);
            if (statement.executeUpdate() != 1) throw new SQLException("Locked account disappeared during update");
        }
    }

    private void updateTransactionStatus(Connection connection, String id, String status, String code, String reason)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE bank_transaction SET status = ?, reason_code = ?, reason = ?, completed_at = CURRENT_TIMESTAMP WHERE transaction_id = ?")) {
            statement.setString(1, status);
            statement.setString(2, code);
            statement.setString(3, truncate(reason, 500));
            statement.setString(4, id);
            statement.executeUpdate();
        }
    }

    private void insertAudit(Connection connection, TransactionRequest request, String outcome, String details, long durationMs)
            throws SQLException {
        String accountId = request.sourceAccount() != null ? request.sourceAccount() : request.destinationAccount();
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO transaction_audit(transaction_id, event_type, outcome, account_id, thread_name, duration_ms, details) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            statement.setString(1, request.transactionId());
            statement.setString(2, request.type().name());
            statement.setString(3, outcome);
            if (accountId == null) statement.setNull(4, Types.VARCHAR);
            else statement.setString(4, accountId);
            statement.setString(5, Thread.currentThread().getName());
            statement.setLong(6, durationMs);
            statement.setString(7, truncate(details, 500));
            statement.executeUpdate();
        }
    }

    private TransactionResult persistTerminalResult(TransactionRequest request, TransactionStatus status,
                                                     String code, String reason, long started) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                insertPending(connection, request);
                updateTransactionStatus(connection, request.transactionId(), status.name(), code, reason);
                insertAudit(connection, request, status.name(), reason, elapsedMillis(started));
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO failed_transaction(transaction_id, error_category, reason) VALUES (?, ?, ?)")) {
                    statement.setString(1, request.transactionId());
                    statement.setString(2, code);
                    statement.setString(3, truncate(reason, 500));
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                if ("23505".equals(e.getSQLState())) throw new DuplicateTransactionException(request.transactionId());
                throw e;
            }
        } catch (SQLException e) {
            log.error("transactionId={} result=OUTCOME_PERSISTENCE_FAILED thread={}",
                    request == null ? null : request.transactionId(), Thread.currentThread().getName(), e);
            throw new IllegalStateException("Could not persist transaction outcome", e);
        }
        long durationMs = elapsedMillis(started);
        log.warn("transactionId={} operation={} accounts={} result={} errorCategory={} thread={} durationMs={}",
                request == null ? null : request.transactionId(), request == null ? null : request.type(), accountLogValue(request), status, code,
                Thread.currentThread().getName(), durationMs);
        return new TransactionResult(request == null ? null : request.transactionId(), status, code, reason);
    }

    private static void rollback(Connection connection, Exception cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackError) {
            cause.addSuppressed(rollbackError);
        }
    }

    private static long elapsedMillis(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) return value;
        return value.substring(0, maxLength);
    }

    private static String accountLogValue(TransactionRequest request) {
        if (request == null) return "none";
        return "source:" + (request.sourceAccount() == null ? "none" : request.sourceAccount())
                + ",destination:" + (request.destinationAccount() == null ? "none" : request.destinationAccount());
    }

    private record Account(BigDecimal balance, String status) {}
}
