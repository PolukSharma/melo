package com.melo.auth;

import org.mindrot.jbcrypt.BCrypt;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.text.Normalizer;

public final class AuthService {
    private final UserDAO users;
    private final int rounds;
    private final String dummyHash;
    public AuthService(UserDAO users) { this(users, 12); }
    // Package-private lower cost is used only in tests. Production uses cost 12.
    AuthService(UserDAO users, int rounds) {
        this.users = users; this.rounds = rounds;
        this.dummyHash = BCrypt.hashpw("not-a-real-password", BCrypt.gensalt(rounds));
    }

    public User register(String username, String password, String confirmation) throws SQLException {
        String clean = validateUsername(username);
        if (password == null || !password.equals(confirmation))
            throw new AccountException(400, "PASSWORD_MISMATCH", "Passwords do not match.", "confirmPassword");
        validatePassword(password);
        // The unique database constraint also handles simultaneous registrations.
        return users.create(clean, BCrypt.hashpw(password, BCrypt.gensalt(rounds)));
    }

    public User login(String username, String password) throws SQLException {
        if (username == null || username.length() > 200 || !validPassword(password)) throw invalidLogin();
        var credentials = users.findCredentials(normalize(username));
        String hash = credentials.map(UserDAO.Credentials::passwordHash).orElse(dummyHash);
        boolean matches;
        try { matches = BCrypt.checkpw(password, hash); }
        catch (IllegalArgumentException e) { matches = false; }
        if (!matches || credentials.isEmpty()) throw invalidLogin();
        return credentials.get().user();
    }

    public User currentUser(long authenticatedUserId) throws SQLException {
        return users.findById(authenticatedUserId).orElseThrow(() ->
                new AccountException(401, "SESSION_EXPIRED", "Please log in again.", null));
    }

    private static String normalize(String username) {
        return Normalizer.normalize(username.strip(), Normalizer.Form.NFC);
    }
    private static String validateUsername(String username) {
        String clean = username == null ? "" : normalize(username);
        int count = clean.codePointCount(0, clean.length());
        if (count < 3 || count > 20)
            throw new AccountException(400, "USERNAME_LENGTH", "Username must be 3-20 characters.", "username");
        if (clean.codePoints().anyMatch(Character::isISOControl))
            throw new AccountException(400, "USERNAME_INVALID", "Username cannot contain control characters.", "username");
        return clean;
    }
    private static boolean validPassword(String password) {
        return password != null && !password.isEmpty() && password.indexOf('\0') < 0
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
    private static void validatePassword(String password) {
        if (!validPassword(password))
            throw new AccountException(400, "PASSWORD_LENGTH", "Password must contain 1-72 UTF-8 bytes and no null characters.", "password");
    }
    private static AccountException invalidLogin() {
        return new AccountException(401, "INVALID_CREDENTIALS", "Invalid username or password.", null);
    }
}
