# Keith integration changes

Based on melo-main-4.zip. This update includes Keith's feed/taste work and the shared database cleanup.
Surpreet's ranking/playlist files are intentionally deferred to the next merge.

## Apply to your existing Git checkout

Prefer applying the accompanying patch from the project root, after committing your current work:

```bash
git apply --check /path/to/melo-keith-integration.patch
git apply /path/to/melo-keith-integration.patch
```

The check stops if your local files have changed incompatibly. Review conflicts rather than
replacing newer teammate changes. Alternatively, use the complete project ZIP in a fresh folder.
If copying files over an existing folder, DELETE src/main/java/com/melo/social/ConnectionSource.java:
copying a folder alone does not remove files deleted in the update.

Your existing Tomcat environment configuration stays as it is. Apply the schema migration in
docs/database.md before restarting. No environment/password file is included in the archive.

## Completed

- Services, jobs, servlets and tests use concrete Database directly; the connection adapter is deleted.
- Database retains environment-based and explicit URL/user/password connections, UTC and driver loading.
- All six tables and feed/taste indexes are in both fresh-install schemas, with a one-time migration.
- The SQL event-shape check explicitly rejects missing required positions; match CHECK/FK conflict fixed.
- Taste matching is included in startup, shutdown and partial-startup cleanup.
- Feed authentication delegates to the shared AuthContext helper.
- Test configuration requires the exact melo_test database; completed social fixtures include tier/score.
- Setup paths, schedule documentation and obsolete handoff instructions are updated.

## Remaining teammate handoff

Ranking mutations/endpoints do not exist yet. The ranking author must insert events on the same
transaction as add/move/remove and invalidate charts after committing. Do not create events from
the browser. Existing rankings remain as they are; the migration does not invent past activity.
Surpreet's screens/shared navigation/CSS can be merged next. Until then, those missing shared UI
assets can leave the Friends page without navigation/base styling; the feed's own assets are present.
