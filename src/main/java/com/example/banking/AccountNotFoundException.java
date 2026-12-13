package com.example.banking;

public final class AccountNotFoundException extends BankingException {
    public AccountNotFoundException(String accountId) { super("ACCOUNT_NOT_FOUND", "Account does not exist: " + accountId); }
}
