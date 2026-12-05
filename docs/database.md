# Database setup and connections

The project uses plain JDBC through `com.melo.db.Database`. Each call returns a new connection, owned and closed by the caller. No pooling dependency is added.

## Create the schema

From the project root, with an administrative MySQL account:

```bash
mysql -u root -p < schema.sql
mysql -u root -p < database/schema_test.sql
```

The root schema is the supplied rough draft, included unchanged: it creates/selects melo and creates its four tables. The test copy differs only in its two database-name statements, creating/selecting melo_test instead. These are fresh-install scripts, not migrations; existing tables cause CREATE TABLE to fail. The draft comments and TODOs are retained as supplied, including historical notes about integration that the Java changes now complete.

The schema supports accounts, cached music metadata, rankings, and follows. Ranking tier/score columns provisionally accept NULL because the existing fixtures omit them. Completed ranking models require both; update fixtures and backfill rows before making them NOT NULL. Tie storage, ranking timestamp semantics, and the undocumented rank_events/taste_matches tables remain undecided.

## Configure Tomcat

Set these environment variables in the process that launches Tomcat, or in Eclipse's Tomcat launch configuration, then restart the server:

| Variable | Example |
| --- | --- |
| MELO_DB_URL | jdbc:mysql://localhost:3306/melo |
| MELO_DB_USER | melo_app |
| MELO_DB_PASSWORD | Your MySQL application password |
| MELO_MB_USER_AGENT | Melo/1.0 (contact: your-email@example.com) |

The application DB user must already exist and have the required privileges on the selected database; credentials and grants are deployment-specific TODOs. Passwords can be explicitly empty for local development, but MELO_DB_PASSWORD must still be set. Java does not automatically read a `.env` file. The music client has a fallback User-Agent if its variable is omitted.

The factory sets Connector/J's UTC conversion/session properties. Keep conflicting credential or timezone overrides out of the JDBC URL.

## Open a connection

Use the configured environment:

```java
try (Connection connection = Database.getConnection()) {
    // SQL work
}
```

Or pass explicit settings without changing the environment:

```java
try (Connection connection = Database.getConnection(
        "jdbc:mysql://localhost:3306/melo_test", "melo_app", password)) {
    // SQL work
}
```

Auth's UserDAO uses Database directly and its constructor takes no arguments. The old auth ConnectionFactory interface is removed. Other modules retain ConnectionSource as an injectable adapter; fromEnvironment() delegates to Database. Existing integration-test connections use the explicit overload, preserving isolated test settings. The only actual DriverManager.getConnection call is inside Database.

## Background jobs

JobsBootstrap is a Jakarta @WebListener, automatically discovered by Tomcat. It starts the existing chart and metadata schedules and stops them on undeployment/shutdown. It also cleans up both schedulers if startup partly fails.

| Job | Schedule |
| --- | --- |
| Public chart refresh | Immediately, then every 15 minutes |
| Music metadata refresh | First after 5 minutes, then 6 hours after each pass finishes |

Create the tables before starting Tomcat because the chart job queries immediately. VisibilityPolicy now invalidates ChartCache after follow/unfollow/privacy changes. Ranking-write invalidation remains pending with the unfinished ranking write service.

## Tests

Set MELO_DB_URL to `jdbc:mysql://localhost:3306/melo_test`, configure the test user's credentials, then run `mvn test`. The existing database tests require the exact melo_test database name and otherwise skip; social fixtures clear their test tables. The new DatabaseTest uses a recording JDBC driver and needs no live database.

Factory/connection checks and schema coverage checks can be performed locally without MySQL, but they do not replace running the Maven suite against MySQL and deploying the WAR on Tomcat.
