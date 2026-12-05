# Keith integration update

Your existing Tomcat environment variables stay unchanged.

1. Apply the accompanying patch from the root of your existing Git checkout (first use git apply
   --check). Or import the complete ZIP into a fresh project folder.
2. If copying over an existing folder, delete src/main/java/com/melo/social/ConnectionSource.java.
   A file copy does not remove deleted source files.
3. On your existing original four-table database, run database/migrations/001_feed.sql ONCE.
   This adds the two feed tables and an index; existing rows are preserved. Do not also run the
   fresh-install schema. Details and the MySQL command are in docs/database.md.
4. Run mvn test with a separate melo_test configuration, then mvn package.
5. Restart your existing Tomcat launch. Check Friends and the taste-match log after one minute.

The feed can be empty until the ranking author connects ranking writes to RankEventDAO on the
same transaction. Surpreet's ranking/playlist UI is intentionally deferred to your next merge.
See docs/keith-integration.md and docs/verification.md for changes and validation limits.
