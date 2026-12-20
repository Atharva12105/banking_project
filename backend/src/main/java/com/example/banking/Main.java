package com.example.banking;

import com.example.banking.service.TransactionService;
import com.zaxxer.hikari.HikariDataSource;
import java.math.BigDecimal;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        if (args.length > 0 && "--server".equals(args[0])) {
            com.example.banking.config.BankingApplication.main(
                    java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length == 1 && "--init-db".equals(args[0])) {
            initializeDatabase();
            return;
        }

        try (HikariDataSource dataSource = (HikariDataSource) DbConfig.createDataSource()) {
            if (args.length == 1 && "--concurrency-demo".equals(args[0])) {
                ConcurrencyScenario.run(dataSource);
                return;
            }
            if (args.length == 1 && "--simulate".equals(args[0])) {
                TransactionSimulator.run(dataSource, TransactionSimulator.DEFAULT_TRANSACTION_COUNT);
                return;
            }
            if (args.length == 2 && "--simulate".equals(args[0])) {
                TransactionSimulator.run(dataSource, Integer.parseInt(args[1]));
                return;
            }
            TransactionRequest request = parseRequest(args);
            TransactionResult result = new TransactionService(dataSource).process(request);
            System.out.printf("Transaction %s: %s%n", result.transactionId(), result.status());
            if (result.reasonCode() != null) {
                System.out.printf("Reason: %s - %s%n", result.reasonCode(), result.reason());
            }
            if (result.status() != TransactionStatus.SUCCESS) System.exit(1);
        } catch (IllegalArgumentException | BankingException e) {
            System.err.println("Transaction was not processed: " + e.getMessage());
            printUsage();
            System.exit(1);
        } catch (Exception e) {
            System.err.println("Transaction command failed: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void initializeDatabase() {
        try (HikariDataSource dataSource = (HikariDataSource) DbConfig.createDataSource()) {
            SchemaInitializer.initialize(dataSource);
            SchemaInitializer.seed(dataSource);
            System.out.println("Database schema and sample data are ready.");
        } catch (Exception e) {
            System.err.println("Database initialization failed: " + e.getMessage());
            System.exit(1);
        }
    }

    private static TransactionRequest parseRequest(String[] args) {
        if (args.length == 4 && "--deposit".equals(args[0])) {
            return TransactionRequest.deposit(args[1], args[2], new BigDecimal(args[3]));
        }
        if (args.length == 4 && "--withdraw".equals(args[0])) {
            return TransactionRequest.withdrawal(args[1], args[2], new BigDecimal(args[3]));
        }
        if (args.length == 5 && "--transfer".equals(args[0])) {
            return TransactionRequest.transfer(args[1], args[2], args[3], new BigDecimal(args[4]));
        }
        printUsage();
        throw new IllegalArgumentException("Invalid command arguments");
    }

    private static void printUsage() {
        System.err.println("Usage:");
        System.err.println("  java -jar banking-transaction-system-1.0.0-SNAPSHOT.jar --init-db");
        System.err.println("  java -jar banking-transaction-system-1.0.0-SNAPSHOT.jar --deposit TXN_ID ACCOUNT AMOUNT");
        System.err.println("  java -jar banking-transaction-system-1.0.0-SNAPSHOT.jar --withdraw TXN_ID ACCOUNT AMOUNT");
        System.err.println("  java -jar banking-transaction-system-1.0.0-SNAPSHOT.jar --transfer TXN_ID SOURCE DESTINATION AMOUNT");
        System.err.println("  java -jar banking-transaction-system-1.0.0-SNAPSHOT.jar --concurrency-demo");
        System.err.println("  java -jar banking-transaction-system-1.0.0-SNAPSHOT.jar --simulate [TRANSACTION_COUNT]");
        System.err.println("  java -jar banking-transaction-system-1.0.0-SNAPSHOT.jar --server");
        System.err.println("Database settings: DB_URL, DB_USER, DB_PASSWORD, DB_POOL_SIZE");
    }
}
