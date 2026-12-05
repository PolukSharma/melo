/* Member 2: item page (item.html?itemId=N). Loads one song or album from api/item and embeds
 * Member 7's average position and rating chart. "Add to my list" hands off to Member 4's ranking
 * page as ranking.html?add={itemId}, which starts the comparisons (agreed in Session 1).
 * API data is only set with textContent. Uses MeloCharts.fetchJson, which unwraps the envelope
 * and redirects to login.html on 401.
 */
(function () {
    'use strict';

    var statusEl = document.getElementById('item-status');
    var detailsEl = document.getElementById('item-details');
    var communityEl = document.getElementById('item-community');

    /** kind: 'loading' | 'empty' | 'error', using the shared .muted, .empty-state, .error-message. */
    function setStatus(message, kind) {
        statusEl.textContent = '';
        var p = document.createElement('p');
        p.className = kind === 'error' ? 'error-message' : kind === 'empty' ? 'empty-state' : 'muted';
        p.setAttribute('role', kind === 'error' ? 'alert' : 'status');
        p.textContent = message;
        statusEl.appendChild(p);
    }

    function addFact(list, label, value) {
        if (value === null || value === undefined || value === '' || value === 0) {
            return;
        }
        var dt = document.createElement('dt');
        dt.textContent = label;
        var dd = document.createElement('dd');
        dd.textContent = String(value);
        list.appendChild(dt);
        list.appendChild(dd);
    }

    function showCover(item) {
        var img = document.getElementById('item-cover');
        var placeholder = document.getElementById('item-cover-placeholder');
        function usePlaceholder() {
            img.hidden = true;
            placeholder.hidden = false;
        }
        if (!item.albumArtUrl) {
            usePlaceholder();
            return;
        }
        img.addEventListener('error', usePlaceholder);
        img.alt = 'Cover art for ' + item.title;
        img.src = item.albumArtUrl;
    }

    function showAction(item) {
        var action = document.getElementById('item-action');
        action.textContent = '';
        if (item.alreadyRanked) {
            var ranked = document.createElement('p');
            ranked.className = 'item-ranked';
            ranked.textContent = 'Already ranked';
            action.appendChild(ranked);
            return;
        }
        // TODO(Member 4): ranking.html reads ?add={itemId} and starts the add flow for that item.
        var add = document.createElement('a');
        add.className = 'btn btn-primary';
        add.href = 'ranking.html?add=' + encodeURIComponent(item.itemId);
        add.textContent = 'Add to my list';
        action.appendChild(add);
    }

    function render(item) {
        document.title = item.title + ' · Melo';
        document.getElementById('item-type').textContent = item.itemType === 'album' ? 'Album' : 'Song';
        document.getElementById('item-title').textContent = item.title;
        document.getElementById('item-artist').textContent = item.artist;
        var facts = document.getElementById('item-facts');
        facts.textContent = '';
        addFact(facts, 'Album', item.album);
        addFact(facts, 'Released', item.releaseYear);
        addFact(facts, 'Tracks', item.trackCount);
        showCover(item);
        showAction(item);

        statusEl.textContent = '';
        detailsEl.hidden = false;
        communityEl.hidden = false;
        window.MeloCharts.mountItemStats(document.getElementById('item-stats'), item.itemId);
        window.MeloCharts.mountRatingChart(document.getElementById('rating-chart'), item.itemId);
    }

    async function load() {
        var itemId = new URLSearchParams(window.location.search).get('itemId');
        if (!itemId || !/^[1-9][0-9]*$/.test(itemId)) {
            setStatus('No item was chosen. Find music on the Explore page.', 'empty');
            return;
        }
        setStatus('Loading…', 'loading');
        try {
            render(await window.MeloCharts.fetchJson('api/item?itemId=' + encodeURIComponent(itemId)));
        } catch (e) {
            setStatus(e.message, 'error');
        }
    }

    load();
})();
