# Verification of ranking and navigation integration

## Passed here

- Compiled 52 business-logic sources with Java source/target 17 and cached dependency jars.
- Type-checked all 69 production Java sources using temporary Jakarta Servlet API doubles. These
  doubles are not shipped and this does not verify Tomcat deployment or Servlet API implementation.
- Executed 51 test method bodies through a native Java harness (temporary copies of JUnit test
  bodies with native assertion helpers, not the JUnit engine). This includes the prior 38 checks,
  seven ranking-list cases and six ranking-service cases. The insertion case covers all 861
  insertion boundaries for lists of sizes 0..40, using the actual Java comparison algorithm.
- Passed 26 controller/auth/session assertions using the actual RankingServlet with temporary
  request/session/response API doubles and fake DAOs: CSRF, session identity, integer validation,
  completion, repeated/stale submissions, cancellation ownership and list responses.
- Passed 34 Node DOM/API assertions using the real frontend scripts and api.js with a fake DOM and
  HTTP backend: search, rank, tie, cancel, move/remove, CSRF, stale versions, saved-write/read-failure
  handling, stale search responses, menu links, logout and playlist reads. This is not a real browser.
- Checked JavaScript syntax, local asset/menu links, canonical Java class filenames and absence of
  numbered Java duplicates, conflict markers or the removed connection adapter.
- Checked both complete schemas and the one-time migration against each other.
- Verified the patch applies to melo-main-5.zip and reproduces the delivered project.

## Still required locally

Maven, MySQL and Tomcat are not installed here; dependency downloads were blocked. Full mvn test /
mvn package, MySQL DDL/index/FK execution, live JDBC integration, Tomcat servlet discovery and actual
browser/Selenium checks were not run. The new RankingDatabaseTest is included for live MySQL checks
when MELO_DB_URL names exactly melo_test; otherwise it skips.

The temporary compile used cached Gson 2.9.1 and jBCrypt 0.4; the native recording-driver checks used
Connector/J 8.3.0. Those jars and all API doubles are excluded from the delivery. The unchanged POM
requires Gson 2.11.0, Connector/J 8.4.0, Jakarta Servlet 6, JUnit 5 and Selenium. Your Tomcat environment
settings are unchanged. Apply migration 002 to the existing database before testing this version.
