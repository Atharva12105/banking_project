package com.example.banking;

import java.math.BigDecimal;

public record TransactionRequest(
        String transactionId,
        TransactionType type,
        BigDecimal amount,
        String sourceAccount,
        String destinationAccount) {

    public static TransactionRequest deposit(String id, String account, BigDecimal amount) {
        return new TransactionRequest(id, TransactionType.DEPOSIT, amount, null, account);
    }

    public static TransactionRequest withdrawal(String id, String account, BigDecimal amount) {
        return new TransactionRequest(id, TransactionType.WITHDRAWAL, amount, account, null);
    }

    public static TransactionRequest transfer(String id, String source, String destination, BigDecimal amount) {
        return new TransactionRequest(id, TransactionType.TRANSFER, amount, source, destination);
    }
}
