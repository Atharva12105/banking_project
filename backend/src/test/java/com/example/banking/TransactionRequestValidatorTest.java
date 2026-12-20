package com.example.banking;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TransactionRequestValidatorTest {
    @Test
    void acceptsValidDepositWithdrawalAndTransferRequests() {
        assertDoesNotThrow(() -> TransactionRequestValidator.validate(
                TransactionRequest.deposit("D-1", "ACC-1", new BigDecimal("10.00"))));
        assertDoesNotThrow(() -> TransactionRequestValidator.validate(
                TransactionRequest.withdrawal("W-1", "ACC-1", new BigDecimal("10.00"))));
        assertDoesNotThrow(() -> TransactionRequestValidator.validate(
                TransactionRequest.transfer("T-1", "ACC-1", "ACC-2", new BigDecimal("10.00"))));
    }

    @Test
    void rejectsNonPositiveOrOverPrecisionAmounts() {
        InvalidTransactionException zero = assertThrows(InvalidTransactionException.class,
                () -> TransactionRequestValidator.validate(
                        TransactionRequest.deposit("D-2", "ACC-1", BigDecimal.ZERO)));
        assertEquals("INVALID_AMOUNT", zero.code());

        InvalidTransactionException precision = assertThrows(InvalidTransactionException.class,
                () -> TransactionRequestValidator.validate(
                        TransactionRequest.deposit("D-3", "ACC-1", new BigDecimal("1.001"))));
        assertEquals("INVALID_AMOUNT", precision.code());
    }

    @Test
    void rejectsAccountFieldsThatDoNotMatchOperation() {
        InvalidTransactionException mismatch = assertThrows(InvalidTransactionException.class,
                () -> TransactionRequestValidator.validate(new TransactionRequest(
                        "D-4", TransactionType.DEPOSIT, new BigDecimal("1.00"), "ACC-1", "ACC-2")));
        assertEquals("INVALID_ACCOUNT_FIELDS", mismatch.code());

        InvalidTransactionException sameTransferAccount = assertThrows(InvalidTransactionException.class,
                () -> TransactionRequestValidator.validate(TransactionRequest.transfer(
                        "T-2", "ACC-1", "ACC-1", new BigDecimal("1.00"))));
        assertEquals("INVALID_ACCOUNT_FIELDS", sameTransferAccount.code());
    }
}
