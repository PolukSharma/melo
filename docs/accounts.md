# Accounts and access

Melo's login and registration pages are `login.html` and `register.html`. The Java package is `com.melo.auth`. On sign-in, Melo opens `ranking.html` when present and falls back to `account.html` during integration.

Auth expects the shared MySQL `users` table with `user_id`, unique `username`, `password_hash`, `is_public`, and `created_at`. Use `MELO_DB_URL`, `MELO_DB_USER`, and `MELO_DB_PASSWORD` in the Tomcat process. `AccountsBootstrap` constructs `UserDAO` without arguments; `UserDAO` opens connections directly through `Database.getConnection()`. See `docs/database.md` for configuration. The filter checks the signed-in session on protected routes. Backend features can retrieve the acting ID with `AuthContext.requireUserId(request)`. The session holds a `Long` under `userId`.

All routes below are relative to `/api/auth/`. The app uses the team's `{"ok":true,"data":{...}}` response and `{"ok":false,"error":{"code":"...","message":"..."}}` for errors.

| Request | Body | Success data |
| --- | --- | --- |
| GET session | | authenticated, csrfToken, and user/redirectUrl when signed in |
| POST register | {"username":"John","password":"Demo2026","confirmPassword":"Demo2026"} | user, csrfToken, redirectUrl |
| POST login | {"username":"John","password":"Demo2026"} | user, csrfToken, redirectUrl |
| GET me | | user |
| POST logout | | redirectUrl |

A user object contains `userId`, `username`, `isPublic`, and `createdAt`. Auth writes need the current `X-CSRF-Token` from session, registration, or login. The module's browser helper sends it for account endpoints. Registration and login replace the prior session. Logout invalidates it. Poluk’s social module owns username updates at `POST /api/profile/update` and privacy changes at `POST /api/profile/visibility`.

Build with `mvn clean package`, then deploy the WAR to Tomcat 10.1 against the team's schema. Use a test database for account testing. Verify registration, login with the wrong and correct password, duplicate names, logout, and 401 from `GET api/auth/me` after logout.
