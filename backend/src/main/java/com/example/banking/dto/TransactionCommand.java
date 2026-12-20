package com.example.banking.dto;

import com.example.banking.TransactionRequest;
import com.example.banking.TransactionType;

import java.math.BigDecimal;

public record TransactionCommand(
        String transactionId,
        TransactionType type,
        BigDecimal amount,
        String sourceAccount,
        String destinationAccount) {

    public TransactionRequest toRequest() {
        return new TransactionRequest(transactionId, type, amount, sourceAccount, destinationAccount);
    }
}
