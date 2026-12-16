package com.example.banking;

public final class TransactionRequestValidator {
    private TransactionRequestValidator() {}

    public static void validate(TransactionRequest request) {
        if (request == null || request.transactionId() == null || request.transactionId().isBlank()
                || request.type() == null || request.amount() == null) {
            throw new InvalidTransactionException("INVALID_REQUEST", "Transaction ID, type, and amount are required");
        }
        if (request.transactionId().length() > 80) {
            throw new InvalidTransactionException("INVALID_TRANSACTION_ID", "Transaction ID exceeds 80 characters");
        }
        if (request.amount().signum() <= 0 || request.amount().scale() > 2 || request.amount().precision() > 19) {
            throw new InvalidTransactionException("INVALID_AMOUNT", "Amount must be positive and fit NUMERIC(19,2)");
        }
        boolean validAccounts = switch (request.type()) {
            case DEPOSIT -> isPresent(request.destinationAccount()) && request.sourceAccount() == null;
            case WITHDRAWAL -> isPresent(request.sourceAccount()) && request.destinationAccount() == null;
            case TRANSFER -> isPresent(request.sourceAccount()) && isPresent(request.destinationAccount())
                    && !request.sourceAccount().equals(request.destinationAccount());
        };
        if (!validAccounts) {
            throw new InvalidTransactionException("INVALID_ACCOUNT_FIELDS", "Account fields do not match transaction type");
        }
    }

    private static boolean isPresent(String value) {
        return value != null && !value.isBlank() && value.length() <= 40;
    }
}
