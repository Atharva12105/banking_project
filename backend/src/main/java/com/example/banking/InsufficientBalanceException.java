package com.example.banking;

public final class InsufficientBalanceException extends BankingException {
    public InsufficientBalanceException(String message) { super("INSUFFICIENT_BALANCE", message); }
}
