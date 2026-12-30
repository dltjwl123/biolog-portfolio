package com.biolog.biologserver.admin.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AdminAccountRepository {
    private final JdbcTemplate jdbc;

    public AdminAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }
    public record Account(UUID id, String email) {}

    public List<Account> findAll() {
        return jdbc.query("select id, email from admin_accounts", (rs, row) ->
                new Account(rs.getObject("id", UUID.class), rs.getString("email")));
    }

    public Optional<Account> findByEmail(String email) {
        return jdbc.query("select id, email from admin_accounts where email = ?", (rs, row) ->
                new Account(rs.getObject("id", UUID.class), rs.getString("email")), email).stream().findFirst();
    }

    public Optional<Account> findEnabledById(UUID id) {
        return jdbc.query("select id, email from admin_accounts where id = ? and enabled = true", (rs, row) ->
                new Account(rs.getObject("id", UUID.class), rs.getString("email")), id).stream().findFirst();
    }

    public boolean existsDisabledByEmail(String email) {
        Integer count = jdbc.queryForObject("select count(*) from admin_accounts where email = ? and enabled = false", Integer.class, email);
        return count != null && count > 0;
    }

    public void insert(UUID id, String email) {
        jdbc.update("insert into admin_accounts(id, email) values (?, ?)", id, email);
    }
}
