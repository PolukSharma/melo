# Melo green UI update

This is the complete ranking-integrated project with the signed-in design matched to login.
Start with docs/ui-refresh.md for applying the UI-only patch or using this full ZIP in a fresh folder.

Keep your existing Tomcat environment settings. This refresh has no new SQL changes. If the prior
ranking integration is not yet deployed, apply its database/migrations/002_ranking.sql once before
using the ranking pages; 001_feed.sql is needed first only when Keith's two tables do not yet exist.
Fresh databases use the full schema instead of the migrations.

Signed-in pages share the green/lime/cream identity and navigation. Registration/login keep their
original design. Existing menu links, search, comparison, ranking, follow, feed and playlist APIs
are preserved. The application remains plain HTML/CSS/JavaScript with no frontend build step.

See docs/data-flow.md for where data comes from. The schema creates empty tables: searches cache
MusicBrainz metadata, user actions create accounts/follows/rankings, and derived pages read those rows.
