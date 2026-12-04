/* Member 2: reusable music search component (Task 2). Member 4 embeds it in the ranking page:
 *
 *   <link rel="stylesheet" href="css/search.css">
 *   <div id="music-search"></div>
 *   <script src="js/melo-search.js"></script>
 *   var search = MeloSearch.mount(document.getElementById('music-search'), {
 *       onAdd: function (item) { ...start the ranking flow for item... }
 *   });
 *   search.markRanked(item.itemId);   // after the ranking is saved
 *
 * item: {itemId, itemType, title, artist, album, releaseYear, albumArtUrl, trackCount, alreadyRanked}
 * Without onAdd, Add opens ranking.html?add={itemId} (the same hand-off the item page uses).
 * API data is only set with textContent. A 401 redirects to login.html.
 */
(function () {
    'use strict';

    var NO_RESULTS = 'No results found. Check your spelling.';
    var mountCount = 0;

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

    async function fetchResults(query) {
        var res;
        try {
            res = await fetch('api/search?q=' + encodeURIComponent(query), { credentials: 'same-origin' });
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

    function cover(item) {
        var placeholder = el('div', 'search-cover search-cover--placeholder', '♫');
        placeholder.setAttribute('aria-hidden', 'true');
        if (!item.albumArtUrl) {
            return placeholder;
        }
        var img = el('img', 'search-cover');
        img.alt = 'Cover art for ' + item.title;
        img.width = 64;
        img.height = 64;
        img.loading = 'lazy';
        img.addEventListener('error', function () {
            img.replaceWith(placeholder);
        });
        img.src = item.albumArtUrl;
        return img;
    }

    function rankedMark() {
        return el('span', 'search-ranked', 'Already ranked');
    }

    function mount(container, options) {
        var opts = options || {};
        var inputId = 'melo-search-input-' + (++mountCount);
        var actionsById = {};
        var latestRequest = 0;

        container.textContent = '';
        var form = el('form', 'search-form');
        form.setAttribute('role', 'search');
        var label = el('label', 'search-label', 'Search songs or albums');
        label.htmlFor = inputId;
        var input = el('input', 'search-input');
        input.type = 'search';
        input.id = inputId;
        input.maxLength = 100;
        input.autocomplete = 'off';
        input.placeholder = 'Title, artist, or album';
        var submit = el('button', 'btn btn-primary search-submit', 'Search');
        submit.type = 'submit';
        var row = el('div', 'search-row');
        row.append(input, submit);
        form.append(label, row);

        var status = el('div', 'search-status');
        status.setAttribute('aria-live', 'polite');
        var list = el('ul', 'search-results');
        list.setAttribute('aria-label', 'Search results');
        var attribution = el('p', 'muted search-attribution',
                'Metadata from MusicBrainz. Cover art from the Cover Art Archive.');
        container.append(form, status, list, attribution);

        /** kind: 'info' | 'notice' | 'empty' | 'error' */
        function setStatus(message, kind) {
            status.textContent = '';
            if (!message) {
                return;
            }
            var cls = kind === 'error' ? 'error-message'
                : kind === 'empty' ? 'empty-state'
                : kind === 'notice' ? 'search-notice' : 'muted';
            var p = el('p', cls, message);
            p.setAttribute('role', kind === 'error' ? 'alert' : 'status');
            status.appendChild(p);
        }

        function addItem(item) {
            if (typeof opts.onAdd === 'function') {
                opts.onAdd(item);
            } else {
                window.location.href = 'ranking.html?add=' + encodeURIComponent(item.itemId);
            }
        }

        function renderItem(item) {
            var li = el('li', 'search-result');
            var text = el('div', 'search-text');
            var title = el('a', 'search-title', item.title);
            title.href = 'item.html?itemId=' + encodeURIComponent(item.itemId);
            var kind = item.itemType === 'album' ? 'Album' : 'Song';
            var meta = item.releaseYear ? kind + ' · ' + item.releaseYear : kind;
            text.append(title, el('p', 'search-artist', item.artist), el('p', 'muted search-meta', meta));

            var action = el('div', 'search-action');
            if (item.alreadyRanked) {
                action.appendChild(rankedMark());
            } else {
                var add = el('button', 'btn btn-secondary search-add', 'Add');
                add.type = 'button';
                add.setAttribute('aria-label', 'Add ' + item.title + ' by ' + item.artist + ' to my list');
                add.addEventListener('click', function () {
                    addItem(item);
                });
                action.appendChild(add);
            }
            actionsById[item.itemId] = action;
            li.append(cover(item), text, action);
            return li;
        }

        async function run(query) {
            var requestId = ++latestRequest;
            list.textContent = '';
            actionsById = {};
            submit.disabled = true;
            setStatus('Searching…', 'info');
            try {
                var data = await fetchResults(query);
                if (requestId !== latestRequest) {
                    return;
                }
                if (data.items.length === 0) {
                    setStatus(data.message || NO_RESULTS, 'empty');
                    return;
                }
                var count = data.items.length + (data.items.length === 1 ? ' result' : ' results');
                setStatus(data.message || count, data.message ? 'notice' : 'info');
                data.items.forEach(function (item) {
                    list.appendChild(renderItem(item));
                });
            } catch (e) {
                if (requestId === latestRequest) {
                    setStatus(e.message, 'error');
                }
            } finally {
                if (requestId === latestRequest) {
                    submit.disabled = false;
                }
            }
        }

        form.addEventListener('submit', function (event) {
            event.preventDefault();
            var query = input.value.trim();
            if (!query) {
                list.textContent = '';
                actionsById = {};
                setStatus('Enter a song, album, or artist.', 'empty');
                input.focus();
                return;
            }
            run(query);
        });

        return {
            /** Shows "Already ranked" on a result once the user has finished ranking it. */
            markRanked: function (itemId) {
                var action = actionsById[itemId];
                if (action) {
                    action.textContent = '';
                    action.appendChild(rankedMark());
                }
            },
            focus: function () {
                input.focus();
            }
        };
    }

    window.MeloSearch = { mount: mount };
})();
