package com.example.banking.config;

import com.example.banking.DbConfig;
import com.example.banking.service.TransactionService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import javax.sql.DataSource;

@SpringBootApplication(scanBasePackages = "com.example.banking")
public class BankingApplication {
    public static void main(String[] args) {
        SpringApplication.run(BankingApplication.class, args);
    }

    @Bean
    DataSource dataSource() {
        return DbConfig.createDataSource();
    }

    @Bean
    TransactionService transactionService(DataSource dataSource) {
        return new TransactionService(dataSource);
    }
}
