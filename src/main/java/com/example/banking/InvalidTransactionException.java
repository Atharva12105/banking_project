package com.example.banking;

public final class InvalidTransactionException extends BankingException {
    public InvalidTransactionException(String code, String message) { super(code, message); }
}
