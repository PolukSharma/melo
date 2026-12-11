package com.melo.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Registration and login validation (TC-02, TC-03, TC-05, TC-06). These rules run before any
 * database call, so the DAO is not needed and the tests run without MySQL.
 */
class AuthServiceTest {

    // A low bcrypt cost keeps the test fast; production uses cost 12.
    private final AuthService auth = new AuthService(null, 4);

    private AccountException registerFails(String username, String password, String confirmation) {
        return assertThrows(AccountException.class,
                () -> auth.register(username, password, confirmation));
    }

    @Test
    @DisplayName("TC-02: a 2-character username is rejected")
    void tooShortUsername() {
        AccountException e = registerFails("ab", "Melo2026", "Melo2026");
        assertEquals("USERNAME_LENGTH", e.code());
        assertEquals(400, e.status());
    }

    @Test
    @DisplayName("TC-02: a 21-character username is rejected")
    void tooLongUsername() {
        AccountException e = registerFails("a".repeat(21), "Melo2026", "Melo2026");
        assertEquals("USERNAME_LENGTH", e.code());
    }

    @Test
    @DisplayName("TC-02: a missing username is rejected")
    void missingUsername() {
        assertEquals("USERNAME_LENGTH", registerFails(null, "Melo2026", "Melo2026").code());
    }

    @Test
    @DisplayName("TC-03: mismatched password confirmation is rejected")
    void passwordsMustMatch() {
        AccountException e = registerFails("John", "Melo2026", "Melo2027");
        assertEquals("PASSWORD_MISMATCH", e.code());
        assertEquals("Passwords do not match.", e.getMessage());
        assertEquals("confirmPassword", e.field());
    }

    @Test
    @DisplayName("Usernames with control characters are rejected")
    void controlCharactersRejected() {
        assertEquals("USERNAME_INVALID", registerFails("jo\u0007hn", "Melo2026", "Melo2026").code());
    }

    @Test
    @DisplayName("Passwords over 72 bytes are rejected because bcrypt would truncate them")
    void passwordTooLong() {
        String longPassword = "p".repeat(73);
        assertEquals("PASSWORD_LENGTH", registerFails("John", longPassword, longPassword).code());
    }

    @Test
    @DisplayName("TC-05/TC-06: bad login input gives one generic error")
    void invalidLoginIsGeneric() {
        AccountException empty = assertThrows(AccountException.class, () -> auth.login("John", ""));
        AccountException none = assertThrows(AccountException.class, () -> auth.login(null, "x"));
        assertEquals(401, empty.status());
        assertEquals("Invalid username or password.", empty.getMessage());
        assertEquals(empty.getMessage(), none.getMessage());
    }
}
