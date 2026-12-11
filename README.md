# Melo

Melo is a web app for ranking songs and albums. Instead of star ratings, you build a personal
ranked list by choosing between two items at a time, follow friends, watch a live feed, and browse
what the community ranks. CSCI 201 final project.

**Stack:** Java 17, Apache Tomcat 10.1 (Jakarta Servlet 6), MySQL 8.0 with JDBC, Gson, jBCrypt,
plain HTML/CSS/JavaScript, Maven, JUnit 5, Selenium. Music data: MusicBrainz and the Cover Art Archive.

## Quick start (local)

1. Install Java 17, Maven 3.6.3+, MySQL 8.0 and Tomcat 10.1.
2. Create the databases and load the schema:

   ```sql
   CREATE DATABASE melo CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
   CREATE USER 'melo_app'@'localhost' IDENTIFIED BY '<db-password>';
   GRANT ALL PRIVILEGES ON melo.* TO 'melo_app'@'localhost';
   ```

   ```bash
   mysql -u melo_app -p melo < database/schema.sql
   ```

3. Give Tomcat these environment variables (for example in `bin/setenv.sh`):

   ```bash
   export MELO_DB_URL="jdbc:mysql://localhost:3306/melo?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8"
   export MELO_DB_USER="melo_app"
   export MELO_DB_PASSWORD="<db-password>"
   export MELO_MB_USER_AGENT="Melo/1.0 ( <your-email> )"
   ```

4. Build and deploy: `mvn clean package -DskipTests`, copy `target/melo.war` into Tomcat's `webapps/`,
   start Tomcat, and open <http://localhost:8080/melo/>.

The full Ubuntu 22.04 deployment steps are in the Deployment Document.

## Tests

Tests run in tagged groups. Create a separate test database first and load `database/schema.sql` into it
(`mysql -u melo_app -p melo_test < database/schema.sql`).

| Command | What runs | Needs |
|---|---|---|
| `mvn test -Dgroups=reference` | Ranking algorithm and ranking timing checks | Nothing extra |
| `mvn test` | All JUnit tests; database tests skip unless `MELO_DB_URL` names `melo_test` | Optional test DB |
| `mvn test -Dgroups=browser -Dmelo.loginUrl=... -Dmelo.rankingUrl=... -Dmelo.testUser=... -Dmelo.testPassword=...` | Selenium login/logout checks | Running Melo, Chrome |

`test_cases.csv` lists all 54 planned cases with the automated test that covers each and a column for
recorded results.

## Layout

- `src/main/java/com/melo/<feature>/` - auth, search, ranking, playlist, social, feed, explore, music, jobs, db
- `src/main/webapp/` - HTML pages, `css/`, `js/`
- `database/` - `schema.sql`, `schema_test.sql`, `migrations/`
- `docs/` - per-feature notes; `process_logs/` - team AI process logs
