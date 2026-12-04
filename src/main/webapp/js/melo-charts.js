/* Member 7: reusable chart and Explore helpers.
 * Plain JS, no dependencies. All DOM text is set with textContent (no innerHTML).
 *
 * Public API (window.MeloCharts):
 *   mountRatingChart(containerEl, itemId)  - bar chart with All/Friends toggle (Member 2 embeds it)
 *   mountItemStats(containerEl, itemId)    - average position and ranked-by count
 *   fetchJson(url)                         - unwraps the {ok,data} / {ok,error} envelope
 */
(function () {
    'use strict';

    var BAND_LABELS = ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '10'];

    /** Fetch and unwrap the Melo envelope. Throws Error(message) on failure.
     *  TODO(Member 1): swap for the shared request helper if one is written. */
    async function fetchJson(url) {
        var res;
        try {
            res = await fetch(url, { credentials: 'same-origin' });
        } catch (e) {
            throw new Error('Could not reach the server. Please try again.');
        }
        if (res.status === 401) {
            window.location.href = 'login.html';
            throw new Error('Please log in.');
        }
        var body;
        try {
            body = await res.json();
        } catch (e) {
            throw new Error('Unexpected response from the server.');
        }
        if (!body.ok) {
            throw new Error((body.error && body.error.message) || 'Something went wrong.');
        }
        return body.data;
    }

    function el(tag, className, text) {
        var node = document.createElement(tag);
        if (className) {
            node.className = className;
        }
        if (text !== undefined) {
            node.textContent = text;
        }
        return node;
    }

    /** kind: 'loading' | 'empty' | 'error'. Uses the shared .muted, .empty-state, .error-message. */
    function setStatus(container, message, kind) {
        container.textContent = '';
        var cls = kind === 'error' ? 'error-message' : kind === 'empty' ? 'empty-state' : 'muted';
        var p = el('p', cls, message);
        p.setAttribute('role', kind === 'error' ? 'alert' : 'status');
        container.appendChild(p);
    }

    // ---------------------------------------------------------------------
    // Rating distribution bar chart
    // ---------------------------------------------------------------------

    function renderBars(chartEl, data) {
        if (data.total === 0) {
            setStatus(chartEl, 'No ratings yet.', 'empty');
            return;
        }
        chartEl.textContent = '';
        var max = Math.max.apply(null, data.bands);
        var list = el('ul', 'rating-chart__bars');
        list.setAttribute('aria-label', 'Rating distribution, ' + data.total + ' ratings');
        data.bands.forEach(function (count, i) {
            var li = el('li', 'rating-chart__col');
            li.setAttribute('aria-label', 'Score ' + BAND_LABELS[i] + ': ' + count + ' ratings');
            li.appendChild(el('span', 'rating-chart__count', String(count)));
            var bar = el('span', 'rating-chart__bar');
            bar.style.height = (max === 0 ? 0 : Math.round((count / max) * 100)) + '%';
            li.appendChild(bar);
            li.appendChild(el('span', 'rating-chart__label', BAND_LABELS[i]));
            list.appendChild(li);
        });
        chartEl.appendChild(list);
    }

    function mountRatingChart(container, itemId) {
        container.textContent = '';
        container.classList.add('rating-chart');

        var toggle = el('div', 'explore-toggle');
        toggle.setAttribute('role', 'group');
        toggle.setAttribute('aria-label', 'Show ratings from');
        var chartEl = el('div', 'rating-chart__body');
        var buttons = {};

        ['all', 'friends'].forEach(function (scope) {
            var b = el('button', 'explore-toggle__btn', scope === 'all' ? 'All' : 'Friends');
            b.type = 'button';
            b.addEventListener('click', function () {
                load(scope);
            });
            buttons[scope] = b;
            toggle.appendChild(b);
        });

        container.appendChild(toggle);
        container.appendChild(chartEl);

        async function load(scope) {
            Object.keys(buttons).forEach(function (s) {
                buttons[s].setAttribute('aria-pressed', String(s === scope));
            });
            setStatus(chartEl, 'Loading ratings…', 'loading');
            try {
                var data = await fetchJson('api/charts/distribution?itemId='
                    + encodeURIComponent(itemId) + '&scope=' + scope);
                renderBars(chartEl, data);
            } catch (e) {
                setStatus(chartEl, e.message, 'error');
            }
        }
        load('all');
    }

    // ---------------------------------------------------------------------
    // Item page stats (Task 6: average rank position)
    // ---------------------------------------------------------------------

    async function mountItemStats(container, itemId) {
        setStatus(container, 'Loading…', 'loading');
        try {
            var item = await fetchJson('api/explore/item?itemId=' + encodeURIComponent(itemId));
            container.textContent = '';
            var text = item.rankCount === 0 || item.averagePosition == null
                ? 'Not ranked by anyone yet.'
                : 'Average rank position: #' + item.averagePosition
                    + ' across ' + item.rankCount + (item.rankCount === 1 ? ' user' : ' users');
            container.appendChild(el('p', 'item-stats', text));
        } catch (e) {
            setStatus(container, e.message, 'error');
        }
    }

    window.MeloCharts = {
        fetchJson: fetchJson,
        mountRatingChart: mountRatingChart,
        mountItemStats: mountItemStats,
        _el: el,
        _setStatus: setStatus
    };
})();
