/* Member 7: Explore page. Depends on melo-charts.js. */
(function () {
    'use strict';

    var C = window.MeloCharts;
    var el = C._el;
    var state = { type: 'song', sort: 'users' };
    var grid = document.getElementById('explore-results');
    var sortSelect = document.getElementById('explore-sort');
    var tabs = document.querySelectorAll('[data-explore-type]');

    function card(item, rankNumber) {
        var li = el('li', 'explore-card');
        var link = el('a', 'explore-card__link');
        // The item page is owned by Member 2.
        link.href = 'item.html?itemId=' + encodeURIComponent(item.itemId);

        if (item.albumArtUrl) {
            var img = el('img', 'explore-card__art');
            img.src = item.albumArtUrl;
            img.alt = 'Cover art for ' + item.title;
            img.loading = 'lazy';
            link.appendChild(img);
        } else {
            var ph = el('div', 'explore-card__art explore-card__art--empty', '♪');
            ph.setAttribute('aria-hidden', 'true');
            link.appendChild(ph);
        }

        var body = el('div', 'explore-card__body');
        body.appendChild(el('span', 'explore-card__rank', '#' + rankNumber));
        body.appendChild(el('h3', 'explore-card__title', item.title));
        var sub = item.artist + (item.releaseYear ? ' · ' + item.releaseYear : '');
        body.appendChild(el('p', 'explore-card__meta', sub));
        body.appendChild(el('p', 'explore-card__stat',
            item.rankCount + (item.rankCount === 1 ? ' user' : ' users')
            + ' · avg position #' + item.averagePosition));
        link.appendChild(body);
        li.appendChild(link);
        return li;
    }

    async function load() {
        C._setStatus(grid, 'Loading…', 'loading');
        try {
            var items = await C.fetchJson('api/explore?type=' + state.type + '&sort=' + state.sort);
            grid.textContent = '';
            if (items.length === 0) {
                C._setStatus(grid, 'Nothing has been ranked in the last 30 days yet.', 'empty');
                return;
            }
            items.forEach(function (item, i) {
                grid.appendChild(card(item, i + 1));
            });
        } catch (e) {
            C._setStatus(grid, e.message, 'error');
        }
    }

    sortSelect.addEventListener('change', function () {
        state.sort = sortSelect.value;
        load();
    });

    tabs.forEach(function (tab) {
        tab.addEventListener('click', function () {
            state.type = tab.getAttribute('data-explore-type');
            tabs.forEach(function (t) {
                t.setAttribute('aria-pressed', String(t === tab));
            });
            load();
        });
    });

    load();
})();
