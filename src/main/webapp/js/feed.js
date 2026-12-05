/*
 * Friends page activity feed (Member 6): Following and For You tabs, newest first, Load more,
 * and a 30-second poll that shows a "new activity" banner instead of moving the page.
 *
 * Uses window.MeloSocial (Member 5's js/social-api.js) for requests, 401 handling, DOM helpers,
 * and cover images, so load this script after social-api.js. Builds DOM with createElement and
 * textContent only; API data never goes through innerHTML.
 */
(function () {
    'use strict';

    const api = window.MeloSocial;
    const root = document.getElementById('feed-root');
    if (!api || !root) {
        return;
    }

    const POLL_MS = 30000;
    const PAGE_SIZE = 50;
    const TABS = [
        {
            id: 'following',
            label: 'Following',
            path: 'api/feed/following',
            empty: 'No activity yet. Follow people to see the songs and albums they rank.'
        },
        {
            id: 'foryou',
            label: 'For You',
            path: 'api/feed/foryou',
            empty: 'No activity from people with similar taste yet. Rank more songs and albums '
                + 'you like, and check back later.'
        }
    ];
    const MINUTE = 60;
    const HOUR = 3600;
    const DAY = 86400;

    const el = api.el;

    // Everything that belongs to the tab on screen. Replaced wholesale when the tab changes.
    let tab = TABS[0];
    let token = 0;            // Bumped on every tab change so late responses are ignored.
    let shown = new Set();    // Event IDs already in the list: the guard against duplicates.
    let newestId = 0;         // Highest event ID in the list (the poll's "after" cursor).
    let olderCursor = null;   // "before" cursor for Load more, or null when there is no more.
    let pending = [];         // Events found by polling, newest first, not yet in the list.
    let pendingMore = false;  // The server has still newer events beyond those in pending.
    let busy = false;         // A page request is in flight.

    // Page structure -----------------------------------------------------------------------

    const tabsBar = el('div', 'feed-tabs');
    tabsBar.setAttribute('role', 'group');
    tabsBar.setAttribute('aria-label', 'Activity feed');
    const tabButtons = TABS.map(function (definition) {
        const button = el('button', 'feed-tab', definition.label);
        button.type = 'button';
        button.addEventListener('click', function () {
            selectTab(definition);
        });
        tabsBar.appendChild(button);
        return button;
    });

    const bannerRegion = el('div', 'feed-banner-region');
    bannerRegion.setAttribute('aria-live', 'polite');
    const banner = el('button', 'feed-banner');
    banner.type = 'button';
    banner.hidden = true;
    banner.addEventListener('click', showPending);
    bannerRegion.appendChild(banner);

    const status = el('div', 'feed-status');
    status.setAttribute('aria-live', 'polite');
    const list = el('ul', 'feed-list');
    const moreButton = el('button', 'feed-more btn btn-secondary', 'Load more');
    moreButton.type = 'button';
    moreButton.hidden = true;
    moreButton.addEventListener('click', loadMore);

    const attribution = el('p', 'feed-attribution');
    attribution.append('Music data from ');
    attribution.appendChild(externalLink('MusicBrainz', 'https://musicbrainz.org'));
    attribution.append('. Cover art from the ');
    attribution.appendChild(externalLink('Cover Art Archive', 'https://coverartarchive.org'));
    attribution.append('.');

    root.replaceChildren(tabsBar, bannerRegion, status, list, moreButton, attribution);

    function externalLink(text, href) {
        const link = el('a', 'feed-link', text);
        link.href = href;
        return link;
    }

    // Event rows ---------------------------------------------------------------------------

    function relativeTime(iso) {
        const then = new Date(iso);
        if (Number.isNaN(then.getTime())) {
            return '';
        }
        const seconds = Math.max(0, Math.round((Date.now() - then.getTime()) / 1000));
        if (seconds < MINUTE) {
            return 'just now';
        }
        if (seconds < HOUR) {
            return Math.floor(seconds / MINUTE) + ' min ago';
        }
        if (seconds < DAY) {
            return Math.floor(seconds / HOUR) + ' h ago';
        }
        return then.toLocaleDateString();
    }

    function listName(item) {
        return item && item.itemType === 'album' ? 'albums' : 'songs';
    }

    /** What happened, as plain text pieces; the item title is set apart so it can be bold. */
    function describe(event) {
        const item = event.item;
        const where = item ? ' in their ' + listName(item) + ' list' : '';
        switch (event.type) {
            case 'add':
                return {
                    before: ' ranked ',
                    after: event.newRank === null ? where : ' at #' + event.newRank + where
                };
            case 'move':
                return {
                    before: ' moved ',
                    after: event.oldRank !== null && event.newRank !== null
                        ? ' from #' + event.oldRank + ' to #' + event.newRank + where
                        : where
                };
            case 'remove':
                // A removed item has no new rank, so none is shown.
                return {
                    before: ' removed ',
                    after: item ? ' from their ' + listName(item) + ' list' : ' from their list'
                };
            default:
                return { before: ' updated ', after: where };
        }
    }

    function eventRow(event) {
        const row = el('li', 'feed-event');
        row.dataset.eventId = String(event.eventId);
        row.tabIndex = -1;

        const title = event.item ? event.item.title : 'an item that is no longer available';
        row.appendChild(api.coverImage(event.item ? event.item.albumArtUrl : null, title));

        const text = describe(event);
        const line = el('p', 'feed-line');
        line.appendChild(api.profileLink(event.user));
        line.append(text.before);
        line.appendChild(el('strong', 'feed-title', title));
        if (event.item && event.item.artist) {
            line.append(' by ' + event.item.artist);
        }
        line.append(text.after);

        const time = el('time', 'feed-time', relativeTime(event.createdAt));
        time.dateTime = event.createdAt;
        const when = new Date(event.createdAt);
        if (!Number.isNaN(when.getTime())) {
            time.title = when.toLocaleString();
        }

        const body = el('div', 'feed-body');
        body.append(line, time);
        row.appendChild(body);
        return row;
    }

    /**
     * Adds events (newest first) to the top or bottom of the list, skipping any already shown.
     * Returns the first row added, or null.
     */
    function renderEvents(events, atTop) {
        const fresh = events.filter(function (event) {
            return !shown.has(event.eventId);
        });
        const rows = fresh.map(function (event) {
            shown.add(event.eventId);
            newestId = Math.max(newestId, event.eventId);
            return eventRow(event);
        });
        if (atTop) {
            list.prepend(...rows);
        } else {
            list.append(...rows);
        }
        return rows.length > 0 ? rows[0] : null;
    }

    // Loading ------------------------------------------------------------------------------

    function syncTabButtons() {
        tabButtons.forEach(function (button, index) {
            button.setAttribute('aria-pressed', TABS[index] === tab ? 'true' : 'false');
        });
    }

    function hideBanner() {
        pending = [];
        pendingMore = false;
        banner.hidden = true;
        banner.textContent = '';
    }

    function showEmptyIfNeeded() {
        if (shown.size === 0) {
            api.showStatus(status, 'empty', tab.empty);
        } else {
            status.replaceChildren();
        }
    }

    async function selectTab(next) {
        tab = next;
        const myToken = ++token;
        shown = new Set();
        newestId = 0;
        olderCursor = null;
        busy = true;
        hideBanner();
        list.replaceChildren();
        moreButton.hidden = true;
        syncTabButtons();
        api.showStatus(status, 'loading', 'Loading…');
        try {
            const page = await api.get(tab.path, { limit: PAGE_SIZE });
            if (myToken !== token) {
                return;
            }
            renderEvents(page.events, false);
            olderCursor = page.nextCursor;
            moreButton.hidden = olderCursor === null;
            showEmptyIfNeeded();
        } catch (err) {
            if (myToken === token) {
                api.showStatus(status, 'error', err.message);
            }
        } finally {
            if (myToken === token) {
                busy = false;
            }
        }
    }

    async function loadMore() {
        if (busy || olderCursor === null) {
            return;
        }
        const myToken = token;
        busy = true;
        moreButton.disabled = true;
        try {
            const page = await api.get(tab.path, { limit: PAGE_SIZE, before: olderCursor });
            if (myToken !== token) {
                return;
            }
            renderEvents(page.events, false);
            olderCursor = page.nextCursor;
            moreButton.hidden = olderCursor === null;
            status.replaceChildren();
        } catch (err) {
            if (myToken === token) {
                api.showStatus(status, 'error', err.message);
            }
        } finally {
            if (myToken === token) {
                busy = false;
                moreButton.disabled = false;
            }
        }
    }

    // Polling ------------------------------------------------------------------------------

    function updateBanner() {
        if (pending.length === 0) {
            banner.hidden = true;
            return;
        }
        const count = pending.length + (pendingMore ? '+' : '');
        banner.textContent = 'Show ' + count + ' new '
            + (pending.length === 1 && !pendingMore ? 'event' : 'events');
        banner.hidden = false;
    }

    /** Moves pending events into the list. The page does not scroll; focus lands on the first. */
    function showPending() {
        const first = renderEvents(pending, true);
        hideBanner();
        status.replaceChildren();
        if (first) {
            first.focus({ preventScroll: true });
        }
    }

    async function poll() {
        if (busy || document.hidden) {
            return;
        }
        const myToken = token;
        try {
            if (shown.size === 0 && pending.length === 0) {
                // Nothing on screen to protect, so show the first activity as soon as it exists.
                const page = await api.get(tab.path, { limit: PAGE_SIZE });
                if (myToken === token && !busy && page.events.length > 0) {
                    renderEvents(page.events, false);
                    olderCursor = page.nextCursor;
                    moreButton.hidden = olderCursor === null;
                    status.replaceChildren();
                }
                return;
            }
            // Ask only for events newer than anything already shown or waiting in the banner.
            const after = Math.max(newestId, pending.length > 0 ? pending[0].eventId : 0);
            const page = await api.get(tab.path, { limit: PAGE_SIZE, after: after });
            if (myToken !== token) {
                return;
            }
            const known = new Set(pending.map(function (event) {
                return event.eventId;
            }));
            const fresh = page.events.filter(function (event) {
                return !shown.has(event.eventId) && !known.has(event.eventId);
            });
            if (fresh.length > 0) {
                pending = fresh.concat(pending);
            }
            pendingMore = page.hasMore;
            updateBanner();
        } catch (err) {
            // A failed poll is not worth interrupting the reader; the next one will retry.
        }
    }

    window.setInterval(poll, POLL_MS);
    document.addEventListener('visibilitychange', function () {
        if (!document.hidden) {
            poll();
        }
    });

    selectTab(TABS[0]);
}());
