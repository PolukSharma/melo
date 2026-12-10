/* Member 7: Community Chart page. Depends on melo-charts.js. */
(function () {
    'use strict';

    var C = window.MeloCharts;
    var el = C._el;
    var state = { type: 'song', scope: 'all' };
    var isGuest = false;
    var list = document.getElementById('chart-results');
    var typeBtns = document.querySelectorAll('[data-chart-type]');
    var scopeBtns = document.querySelectorAll('[data-chart-scope]');

    function row(item, rank) {
        var li = el('li', 'chart-row');
        li.appendChild(el('span', 'chart-row__rank', String(rank)));

        var info = el('div', 'chart-row__info');
        // Item pages need an account, so guests see plain titles.
        var link = el(isGuest ? 'span' : 'a', 'chart-row__title', item.title);
        if (!isGuest) {
            link.href = 'item.html?itemId=' + encodeURIComponent(item.itemId);
        }
        info.appendChild(link);
        info.appendChild(el('p', 'chart-row__meta', item.artist));
        li.appendChild(info);

        var stats = el('div', 'chart-row__stats');
        stats.appendChild(el('span', 'chart-row__score', item.chartScore.toFixed(2)));
        stats.appendChild(el('span', 'chart-row__detail',
            'avg ' + item.averageScore.toFixed(1) + ' · ' + item.rankCount
            + (item.rankCount === 1 ? ' rating' : ' ratings')));
        li.appendChild(stats);
        return li;
    }

    async function load() {
        C._setStatus(list, 'Loading…', 'loading');
        try {
            var items = await C.fetchJson('api/charts/community?type=' + state.type
                + '&scope=' + state.scope);
            list.textContent = '';
            if (items.length === 0) {
                C._setStatus(list, state.scope === 'friends'
                    ? 'Your friends have not ranked anything in the last 30 days.'
                    : 'No ratings in the last 30 days yet.', 'empty');
                return;
            }
            items.forEach(function (item, i) {
                list.appendChild(row(item, i + 1));
            });
        } catch (e) {
            C._setStatus(list, e.message, 'error');
        }
    }

    function wire(buttons, attr, key) {
        buttons.forEach(function (btn) {
            btn.addEventListener('click', function () {
                state[key] = btn.getAttribute(attr);
                buttons.forEach(function (b) {
                    b.setAttribute('aria-pressed', String(b === btn));
                });
                load();
            });
        });
    }

    wire(typeBtns, 'data-chart-type', 'type');
    wire(scopeBtns, 'data-chart-scope', 'scope');

    // Guests only see public ratings: hide the Friends toggle. Wait for navigation.js to tell us
    // whether the visitor is signed in.
    function start(guest) {
        isGuest = guest;
        if (guest && scopeBtns.length) {
            scopeBtns[0].parentElement.style.display = 'none';
        }
        load();
    }
    if (document.documentElement.dataset.guest === 'true') {
        start(true);
    } else {
        document.addEventListener('melo:nav-ready', function (e) {
            start(Boolean(e.detail && e.detail.guest));
        }, { once: true });
    }
})();
