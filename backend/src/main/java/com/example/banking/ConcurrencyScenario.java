package com.example.banking;

import com.example.banking.service.TransactionService;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class ConcurrencyScenario {
    private ConcurrencyScenario() {}

    public static void run(DataSource dataSource) {
        String scenarioId = UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String customerId = "CONC-C-" + scenarioId;
        String accountId = "CONC-A-" + scenarioId;
        String withdrawalId1 = "CONC-7K-" + scenarioId;
        String withdrawalId2 = "CONC-5K-" + scenarioId;
        createScenarioAccount(dataSource, customerId, accountId);

        CyclicBarrier startTogether = new CyclicBarrier(2);
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                2, 2, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(2));
        try {
            TransactionService service = new TransactionService(dataSource);
            Future<TransactionResult> sevenThousand = executor.submit(() -> {
                startTogether.await();
                return service.process(TransactionRequest.withdrawal(
                        withdrawalId1, accountId, new BigDecimal("7000.00")));
            });
            Future<TransactionResult> fiveThousand = executor.submit(() -> {
                startTogether.await();
                return service.process(TransactionRequest.withdrawal(
                        withdrawalId2, accountId, new BigDecimal("5000.00")));
            });

            TransactionResult result1 = sevenThousand.get(60, TimeUnit.SECONDS);
            TransactionResult result2 = fiveThousand.get(60, TimeUnit.SECONDS);
            BigDecimal finalBalance = readBalance(dataSource, accountId);
            long successes = (result1.status() == TransactionStatus.SUCCESS ? 1 : 0)
                    + (result2.status() == TransactionStatus.SUCCESS ? 1 : 0);
            long rejected = (result1.status() == TransactionStatus.REJECTED ? 1 : 0)
                    + (result2.status() == TransactionStatus.REJECTED ? 1 : 0);
            boolean expectedFinalBalance = finalBalance.compareTo(new BigDecimal("3000.00")) == 0
                    || finalBalance.compareTo(new BigDecimal("5000.00")) == 0;
            boolean passed = successes == 1 && rejected == 1 && expectedFinalBalance;

            System.out.printf("7,000 withdrawal: %s%n", result1.status());
            System.out.printf("5,000 withdrawal: %s%n", result2.status());
            System.out.printf("Final balance: %s%n", finalBalance.toPlainString());
            System.out.printf("Concurrency scenario: %s%n", passed ? "PASS" : "FAIL");
            if (!passed) throw new IllegalStateException("Both withdrawals must not succeed and balance must stay non-negative");
            System.out.println("Scenario account and transactions remain in the database for audit.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrency scenario interrupted", e);
        } catch (ExecutionException | java.util.concurrent.TimeoutException e) {
            throw new IllegalStateException("Concurrency scenario did not complete", e);
        } finally {
            executor.shutdownNow();
        }
    }

    private static void createScenarioAccount(DataSource dataSource, String customerId, String accountId) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement customer = connection.prepareStatement(
                    "INSERT INTO customer(customer_id, full_name) VALUES (?, ?)");
                 PreparedStatement account = connection.prepareStatement(
                         "INSERT INTO account(account_id, customer_id, balance, status) VALUES (?, ?, ?, 'ACTIVE')")) {
                customer.setString(1, customerId);
                customer.setString(2, "Concurrency Scenario Customer");
                customer.executeUpdate();
                account.setString(1, accountId);
                account.setString(2, customerId);
                account.setBigDecimal(3, new BigDecimal("10000.00"));
                account.executeUpdate();
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create the concurrency scenario account", e);
        }
    }

    private static BigDecimal readBalance(DataSource dataSource, String accountId) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT balance FROM account WHERE account_id = ?")) {
            statement.setString(1, accountId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SQLException("Scenario account not found after processing");
                return result.getBigDecimal("balance");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read the final scenario balance", e);
        }
    }
}
