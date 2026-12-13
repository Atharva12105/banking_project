package com.example.banking;

public record TransactionResult(String transactionId, TransactionStatus status, String reasonCode, String reason) {}
