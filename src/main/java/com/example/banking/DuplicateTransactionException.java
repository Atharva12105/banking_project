package com.example.banking;

public final class DuplicateTransactionException extends BankingException {
    public DuplicateTransactionException(String transactionId) {
        super("DUPLICATE_TRANSACTION", "Transaction ID has already been used: " + transactionId);
    }
}
