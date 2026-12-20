package com.example.banking.controller;

import com.example.banking.TransactionResult;
import com.example.banking.service.TransactionService;
import com.example.banking.dto.TransactionCommand;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {
    private final TransactionService transactions;

    public TransactionController(TransactionService transactions) {
        this.transactions = transactions;
    }

    @PostMapping
    public TransactionResult process(@RequestBody TransactionCommand command) {
        return transactions.process(command.toRequest());
    }
}
