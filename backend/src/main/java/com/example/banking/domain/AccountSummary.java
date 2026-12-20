package com.example.banking.domain;

import java.math.BigDecimal;

public record AccountSummary(String accountId, BigDecimal balance, String status) {}
