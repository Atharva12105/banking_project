package com.example.banking.controller;

import com.example.banking.BankingException;
import com.example.banking.DuplicateTransactionException;
import com.example.banking.dto.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(DuplicateTransactionException.class)
    public ResponseEntity<ApiError> duplicate(DuplicateTransactionException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(exception.code(), exception.getMessage()));
    }

    @ExceptionHandler(BankingException.class)
    public ResponseEntity<ApiError> invalidRequest(BankingException exception) {
        return ResponseEntity.badRequest().body(new ApiError(exception.code(), exception.getMessage()));
    }
}
