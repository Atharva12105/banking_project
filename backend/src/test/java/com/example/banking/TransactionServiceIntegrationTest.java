package com.example.banking;

import com.example.banking.service.TransactionService;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
// import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionServiceIntegrationTest {
    private static HikariDataSource dataSource;
    private static TransactionService transactionService;

    private final Set<String> transactionIds = new HashSet<>();
    private final Set<String> accountIds = new HashSet<>();
    private final Set<String> customerIds = new HashSet<>();

    @BeforeAll
    static void connectToDedicatedTestDatabase() {
        String url = System.getenv("TEST_DB_URL");
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("Set TEST_DB_URL to a dedicated PostgreSQL test database before running integration tests");
        }
        String urlWithoutQuery = url.split("\\?", 2)[0];
        if (urlWithoutQuery.endsWith("/banking_db")) {
            throw new IllegalStateException("TEST_DB_URL must not point to the regular banking_db database");
        }

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(env("TEST_DB_USER", "postgres"));
        config.setPassword(env("TEST_DB_PASSWORD", "postgres"));
        config.setMaximumPoolSize(8);
        config.setPoolName("banking-test-pool");
        dataSource = new HikariDataSource(config);
        SchemaInitializer.initialize(dataSource);
        transactionService = new TransactionService(dataSource);
    }

    @AfterAll
    static void closeDataSource() {
        if (dataSource != null) dataSource.close();
    }

    @BeforeEach
    void resetTrackedRows() {
        transactionIds.clear();
        accountIds.clear();
        customerIds.clear();
    }

    @AfterEach
    void removeTestRows() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            deleteById(connection, "failed_transaction", "transaction_id", transactionIds);
            deleteById(connection, "transaction_audit", "transaction_id", transactionIds);
            deleteById(connection, "bank_transaction", "transaction_id", transactionIds);
            deleteById(connection, "account", "account_id", accountIds);
            deleteById(connection, "customer", "customer_id", customerIds);
        }
    }

    @Test
    void depositCreditsActiveAccountAndPersistsSuccess() throws Exception {
        Fixture fixture = createAccount("100.00");
        String transactionId = transactionId("DEP");

        TransactionResult result = transactionService.process(
                TransactionRequest.deposit(transactionId, fixture.accountId(), new BigDecimal("25.50")));

        assertEquals(TransactionStatus.SUCCESS, result.status());
        assertEquals(0, new BigDecimal("125.50").compareTo(readBalance(fixture.accountId())));
        assertEquals("SUCCESS", readTransactionStatus(transactionId));
    }

    @Test
    void transferDebitsAndCreditsBothAccountsAtomically() throws Exception {
        Fixture source = createAccount("500.00");
        Fixture destination = createAccount("100.00");
        String transactionId = transactionId("TRF");

        TransactionResult result = transactionService.process(TransactionRequest.transfer(
                transactionId, source.accountId(), destination.accountId(), new BigDecimal("125.00")));

        assertEquals(TransactionStatus.SUCCESS, result.status());
        assertEquals(0, new BigDecimal("375.00").compareTo(readBalance(source.accountId())));
        assertEquals(0, new BigDecimal("225.00").compareTo(readBalance(destination.accountId())));
    }

    @Test
    void insufficientWithdrawalIsRejectedWithoutChangingBalance() throws Exception {
        Fixture fixture = createAccount("400.00");
        String transactionId = transactionId("LOW");

        TransactionResult result = transactionService.process(TransactionRequest.withdrawal(
                transactionId, fixture.accountId(), new BigDecimal("500.00")));

        assertEquals(TransactionStatus.REJECTED, result.status());
        assertEquals("INSUFFICIENT_BALANCE", result.reasonCode());
        assertEquals(0, new BigDecimal("400.00").compareTo(readBalance(fixture.accountId())));
        assertEquals("REJECTED", readTransactionStatus(transactionId));
    }

    @Test
    void duplicateTransactionIdDoesNotApplyDepositTwice() throws Exception {
        Fixture fixture = createAccount("100.00");
        String transactionId = transactionId("DUP");
        TransactionRequest request = TransactionRequest.deposit(
                transactionId, fixture.accountId(), new BigDecimal("80.00"));

        assertEquals(TransactionStatus.SUCCESS, transactionService.process(request).status());
        assertThrows(DuplicateTransactionException.class, () -> transactionService.process(request));

        assertEquals(0, new BigDecimal("180.00").compareTo(readBalance(fixture.accountId())));
    }

    @Test
    void concurrentWithdrawalsNeverOverdrawAccountAcrossRepeatedRuns() throws Exception {
        for (int iteration = 0; iteration < 20; iteration++) {
            Fixture fixture = createAccount("10000.00");
            String withdraw7kId = transactionId("W7");
            String withdraw5kId = transactionId("W5");
            CyclicBarrier startTogether = new CyclicBarrier(2);
            ExecutorService workers = Executors.newFixedThreadPool(2);
            try {
                Future<TransactionResult> withdraw7k = workers.submit(() -> {
                    startTogether.await();
                    return transactionService.process(TransactionRequest.withdrawal(
                            withdraw7kId, fixture.accountId(), new BigDecimal("7000.00")));
                });
                Future<TransactionResult> withdraw5k = workers.submit(() -> {
                    startTogether.await();
                    return transactionService.process(TransactionRequest.withdrawal(
                            withdraw5kId, fixture.accountId(), new BigDecimal("5000.00")));
                });

                TransactionResult result7k = withdraw7k.get(30, TimeUnit.SECONDS);
                TransactionResult result5k = withdraw5k.get(30, TimeUnit.SECONDS);
                long successes = (result7k.status() == TransactionStatus.SUCCESS ? 1 : 0)
                        + (result5k.status() == TransactionStatus.SUCCESS ? 1 : 0);
                long rejections = (result7k.status() == TransactionStatus.REJECTED ? 1 : 0)
                        + (result5k.status() == TransactionStatus.REJECTED ? 1 : 0);
                BigDecimal finalBalance = readBalance(fixture.accountId());

                assertEquals(1, successes, "Exactly one withdrawal should succeed on iteration " + iteration);
                assertEquals(1, rejections, "The other withdrawal should be rejected on iteration " + iteration);
                assertTrue(finalBalance.compareTo(new BigDecimal("3000.00")) == 0
                                || finalBalance.compareTo(new BigDecimal("5000.00")) == 0,
                        "Final balance must reflect exactly one withdrawal on iteration " + iteration);
            } catch (ExecutionException e) {
                throw new AssertionError("Concurrent withdrawal task failed on iteration " + iteration, e.getCause());
            } finally {
                workers.shutdownNow();
            }
        }
    }

    private Fixture createAccount(String startingBalance) throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String customerId = "TEST-C-" + suffix;
        String accountId = "TEST-A-" + suffix;
        customerIds.add(customerId);
        accountIds.add(accountId);

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement customer = connection.prepareStatement(
                    "INSERT INTO customer(customer_id, full_name) VALUES (?, 'Integration Test Customer')");
                 PreparedStatement account = connection.prepareStatement(
                         "INSERT INTO account(account_id, customer_id, balance, status) VALUES (?, ?, ?, 'ACTIVE')")) {
                customer.setString(1, customerId);
                customer.executeUpdate();
                account.setString(1, accountId);
                account.setString(2, customerId);
                account.setBigDecimal(3, new BigDecimal(startingBalance));
                account.executeUpdate();
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw e;
            }
        }
        return new Fixture(customerId, accountId);
    }

    private String transactionId(String prefix) {
        String id = "TEST-" + prefix + "-" + UUID.randomUUID().toString().replace("-", "");
        transactionIds.add(id);
        return id;
    }

    private BigDecimal readBalance(String accountId) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT balance FROM account WHERE account_id = ?")) {
            statement.setString(1, accountId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new AssertionError("Missing test account " + accountId);
                return result.getBigDecimal("balance");
            }
        }
    }

    private String readTransactionStatus(String transactionId) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT status FROM bank_transaction WHERE transaction_id = ?")) {
            statement.setString(1, transactionId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new AssertionError("Missing test transaction " + transactionId);
                return result.getString("status");
            }
        }
    }

    private static void deleteById(Connection connection, String table, String column, Set<String> ids)
            throws Exception {
        String sql = "DELETE FROM " + table + " WHERE " + column + " = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (String id : new ArrayList<>(ids)) {
                statement.setString(1, id);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private record Fixture(String customerId, String accountId) {}
}
