# Ranking backend

## Implemented

- `RankingSession` performs in-memory binary insertion, skip, tie, and re-rank comparisons.
- `TierSpan` finds the insertion boundaries for an ordered Liked/Okay/Disliked list, including
  empty tiers.
- `ScoreMath` calculates a tier score; `TierScoreRecalculator` recalculates ordered tie groups
  without assuming how ties are stored; `RankedEntry` validates a persisted entry's IDs, position,
  timestamp, tier, and one-decimal score.
- `RankedEntryDAO` reads ranked lists, shared items, and the user's already-ranked item IDs. It
  accepts a caller-owned connection and applies the shared visibility SQL to other users' lists.

The service, servlet, write transactions, and endpoint examples are not documented as contracts
yet. Agree their request/response shapes with Member 4 before publishing them.

## Pending integration decisions

- **Member 8:** finalize tier, tie-group, score, item-type/list-position storage and database
  connection setup before implementing database writes. Tie metadata is deliberately absent from
  `RankedEntry` until the storage decision is final.
- **Member 6:** provide the `RankEventDAO` API so add, move, and remove events can be written in the
  same transaction as list changes.
- **Member 7:** confirm whether a re-rank refreshes `added_at` for the 30-day window.
- **Member 4:** agree the comparison-state JSON and endpoint contract before adding the servlet.
- **Member 8:** update `melo_test` fixtures if the final schema adds required ranking columns.

Pure ranking tests are in `src/test/java/com/melo/ranking/`. Ranked-entry SQL integration tests use
the social test fixtures and run only when `MELO_DB_URL` points to `melo_test`.
