package com.melo.auth;

import java.sql.*;
import java.util.Optional;

/** Every query uses bound parameters. Each call closes its connection. */
public final class UserDAO {
    private final ConnectionFactory connections;
    public UserDAO(ConnectionFactory connections) { this.connections = connections; }

    public record Credentials(User user, String passwordHash) {}

    public Optional<Credentials> findCredentials(String username) throws SQLException {
        try (Connection c = connections.open(); PreparedStatement p = c.prepareStatement(
                "SELECT user_id, username, password_hash, is_public, created_at FROM users WHERE username = ?")) {
            p.setString(1, username);
            try (ResultSet r = p.executeQuery()) {
                return r.next() ? Optional.of(new Credentials(readUser(r), r.getString("password_hash"))) : Optional.empty();
            }
        }
    }

    public Optional<User> findById(long userId) throws SQLException {
        try (Connection c = connections.open(); PreparedStatement p = c.prepareStatement(
                "SELECT user_id, username, is_public, created_at FROM users WHERE user_id = ?")) {
            p.setLong(1, userId);
            try (ResultSet r = p.executeQuery()) { return r.next() ? Optional.of(readUser(r)) : Optional.empty(); }
        }
    }

    public User create(String username, String passwordHash) throws SQLException {
        try (Connection c = connections.open(); PreparedStatement p = c.prepareStatement(
                "INSERT INTO users (username, password_hash) VALUES (?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            p.setString(1, username); p.setString(2, passwordHash); p.executeUpdate();
            try (ResultSet keys = p.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("No generated user ID");
                return findById(keys.getLong(1)).orElseThrow(() -> new SQLException("Created user not found"));
            }
        } catch (SQLException e) { throw translateDuplicate(e); }
    }

    private static User readUser(ResultSet r) throws SQLException {
        return new User(r.getLong("user_id"), r.getString("username"), r.getBoolean("is_public"),
                r.getTimestamp("created_at").toInstant().toString());
    }
    private static SQLException translateDuplicate(SQLException e) {
        if (e.getErrorCode() == 1062 || "23505".equals(e.getSQLState()))
            throw new AccountException(409, "USERNAME_TAKEN", "That username is taken.", "username");
        return e;
    }
}
