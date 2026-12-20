package com.example.banking;

import com.example.banking.service.TransactionService;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class TransactionSimulator {
    public static final int DEFAULT_TRANSACTION_COUNT = 50_000;
    private static final int[] WORKER_COUNTS = {1, 5, 10, 20};
    private static final List<String> SAMPLE_ACCOUNTS = List.of("ACC1001", "ACC1002", "ACC2001");

    private TransactionSimulator() {}

    public static void run(DataSource dataSource, int transactionCount) {
        if (transactionCount <= 0) throw new IllegalArgumentException("Transaction count must be positive");

        TransactionService service = new TransactionService(dataSource);
        List<BenchmarkResult> results = new ArrayList<>();
        System.out.printf("Running %,d deposit transactions for each worker count.%n", transactionCount);
        System.out.println("Workers | Success | Rejected | Failed | Errors | Time (s) | TPS");

        for (int workers : WORKER_COUNTS) {
            BenchmarkResult result = runOnce(service, transactionCount, workers);
            results.add(result);
            System.out.printf("%7d | %7d | %8d | %6d | %6d | %8.2f | %.2f%n",
                    result.workers(), result.successes(), result.rejected(), result.failed(), result.errors(),
                    result.durationMillis() / 1_000.0, result.transactionsPerSecond());
        }
        appendCsv(results);
        System.out.println("Results appended to performance-results.csv");
    }

    private static BenchmarkResult runOnce(TransactionService service, int transactionCount, int workers) {
        String runId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        List<TransactionRequest> workload = new ArrayList<>(transactionCount);
        for (int i = 0; i < transactionCount; i++) {
            String transactionId = "SIM-" + runId + "-W" + workers + "-" + i;
            String accountId = SAMPLE_ACCOUNTS.get(i % SAMPLE_ACCOUNTS.size());
            workload.add(TransactionRequest.deposit(transactionId, accountId, BigDecimal.ONE));
        }

        int queueCapacity = Math.max(32, workers * 8);
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                workers, workers, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                new ThreadPoolExecutor.AbortPolicy());
        executor.prestartAllCoreThreads();

        CompletionService<TransactionResult> completions = new ExecutorCompletionService<>(executor);
        // Count running and queued tasks together. Keeping this at or below the
        // queue capacity guarantees submissions remain bounded even before idle
        // workers have drained queued tasks.
        int maximumInFlight = queueCapacity;
        long started = System.nanoTime();
        try {
            long successes = 0;
            long rejected = 0;
            long failed = 0;
            long errors = 0;
            int submitted = 0;
            int completed = 0;
            while (completed < transactionCount) {
                while (submitted < transactionCount && submitted - completed < maximumInFlight) {
                    TransactionRequest request = workload.get(submitted++);
                    completions.submit(() -> service.process(request));
                }
                try {
                    TransactionStatus status = completions.take().get().status();
                    switch (status) {
                        case SUCCESS -> successes++;
                        case REJECTED -> rejected++;
                        case FAILED -> failed++;
                    }
                    completed++;
                } catch (ExecutionException e) {
                    errors++;
                    completed++;
                }
            }

            long durationMillis = Math.max(1, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            double transactionsPerSecond = transactionCount / (durationMillis / 1_000.0);
            return new BenchmarkResult(workers, successes, rejected, failed, errors,
                    durationMillis, transactionsPerSecond);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Benchmark interrupted", e);
        } finally {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(1, TimeUnit.MINUTES)) executor.shutdownNow();
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    private static void appendCsv(List<BenchmarkResult> results) {
        Path path = Path.of("performance-results.csv");
        StringBuilder content = new StringBuilder();
        try {
            if (!Files.exists(path) || Files.size(path) == 0) {
                content.append("run_at,workers,transaction_count,success,rejected,failed,errors,duration_ms,tps\n");
            }
            String runAt = Instant.now().toString();
            for (BenchmarkResult result : results) {
                long total = result.successes() + result.rejected() + result.failed() + result.errors();
                content.append(runAt).append(',').append(result.workers()).append(',').append(total).append(',')
                        .append(result.successes()).append(',').append(result.rejected()).append(',')
                        .append(result.failed()).append(',').append(result.errors()).append(',')
                        .append(result.durationMillis()).append(',').append(String.format(java.util.Locale.ROOT, "%.2f", result.transactionsPerSecond()))
                        .append('\n');
            }
            Files.writeString(path, content, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception e) {
            System.err.println("Could not save performance-results.csv: " + e.getMessage());
        }
    }

    private record BenchmarkResult(int workers, long successes, long rejected, long failed,
                                   long errors, long durationMillis, double transactionsPerSecond) {}
}
