# Integration notes

Melo is one Maven WAR (`melo.war`) for Tomcat 10.1, Java 17, MySQL 8.0. See `README.md` for the
build and deploy steps and `docs/` for per-feature notes.

- Fresh install: create the `melo` database, then `mysql -u melo_app -p melo < database/schema.sql`.
- Upgrading an older database: apply `database/migrations/001_feed.sql` (only if the feed tables are
  missing) and then `002_ranking.sql`, once each.
- Data flow: the schema creates empty tables. Searches cache MusicBrainz metadata in `items`, user
  actions create accounts, follows and rankings, and Explore, charts, feeds and playlists read those rows.
- Signed-in pages share `css/shared.css` and `js/navigation.js`. The app is plain HTML, CSS and
  JavaScript with no frontend build step.
