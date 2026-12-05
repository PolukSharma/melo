package com.melo.search;

import static com.melo.search.SearchFakes.album;
import static com.melo.search.SearchFakes.song;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.music.MusicSourceException;
import com.melo.music.MusicSourceException.Reason;
import com.melo.search.SearchFakes.FakeItemDAO;
import com.melo.search.SearchFakes.FakeSource;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Refresh logic with fakes. Which items count as older than 30 days is decided in SQL and tested
 * in ItemDAOTest (TC-49).
 */
class MetadataRefreshJobTest {

    private final FakeSource source = new FakeSource();
    private final FakeItemDAO dao = new FakeItemDAO();
    private final MetadataRefreshJob job = new MetadataRefreshJob(source, new com.melo.db.Database() { @Override public java.sql.Connection connect() { return null; } }, dao, 0);

    @Test
    @DisplayName("TC-49: only stale items are looked up, and their new metadata is saved")
    void onlyStaleItemsAreRefreshed() throws Exception {
        long stale = dao.add(album("a1", "Old Title", null)).getItemId();
        dao.add(song("s1", "Recent"));
        dao.staleIds.add(stale);
        source.lookupResults.put("a1", album("a1", "New Title", 12));

        assertEquals(1, job.refreshStale());

        assertEquals(List.of("a1"), source.lookedUp);
        assertEquals("New Title", dao.findById(null, stale).orElseThrow().getTitle());
        assertEquals(1, dao.upserted.size(), "only the items table is written");
    }

    @Test
    void anItemTheSourceNoLongerHasKeepsItsDataAndIsMarkedChecked() throws Exception {
        long id = dao.add(song("gone", "Deleted Upstream")).getItemId();
        dao.staleIds.add(id);

        assertEquals(1, job.refreshStale());

        assertEquals(List.of(id), dao.markedRefreshed);
        assertEquals("Deleted Upstream", dao.findById(null, id).orElseThrow().getTitle());
        assertTrue(dao.upserted.isEmpty());
    }

    @Test
    void aSourceOutageStopsThePassAndLeavesItemsForTheNextRun() throws Exception {
        dao.staleIds.add(dao.add(song("s1", "One")).getItemId());
        dao.staleIds.add(dao.add(song("s2", "Two")).getItemId());
        source.lookupFailure = new MusicSourceException(Reason.RATE_LIMITED, "busy");

        assertEquals(0, job.refreshStale());

        assertEquals(1, source.lookedUp.size(), "stops after the first failure");
        assertTrue(dao.upserted.isEmpty());
        assertTrue(dao.markedRefreshed.isEmpty());
    }

    @Test
    void runNeverThrowsSoTheScheduleKeepsGoing() {
        dao.failFindStale = true;
        job.run();
    }
}
