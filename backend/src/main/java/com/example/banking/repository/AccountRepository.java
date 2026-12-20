package com.example.banking.repository;

import com.example.banking.domain.AccountSummary;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

@Repository
public class AccountRepository {
    private final DataSource dataSource;

    public AccountRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<AccountSummary> findAll() {
        String sql = "SELECT account_id, balance, status FROM account ORDER BY account_id";
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(sql);
             var rows = statement.executeQuery()) {
            List<AccountSummary> accounts = new ArrayList<>();
            while (rows.next()) {
                accounts.add(new AccountSummary(rows.getString("account_id"),
                        rows.getBigDecimal("balance"), rows.getString("status")));
            }
            return accounts;
        } catch (SQLException e) {
            throw new IllegalStateException("Could not load accounts", e);
        }
    }
}
