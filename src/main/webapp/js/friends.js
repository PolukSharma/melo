/*
 * Friends page user search (Member 5). Member 6 mounts the feed into #feed-root.
 */
(function () {
    'use strict';

    const api = window.MeloSocial;
    const form = document.getElementById('friends-search-form');
    const input = document.getElementById('friends-search-input');
    const results = document.getElementById('friends-search-results');
    const actionError = document.getElementById('friends-action-error');

    let latestSearch = 0;

    function showActionError(message) {
        actionError.textContent = message;
        actionError.hidden = false;
    }

    async function search(query) {
        const searchId = ++latestSearch;
        actionError.hidden = true;
        api.showStatus(results, 'loading', 'Loading…');
        try {
            const users = await api.get('api/social/search', { q: query });
            if (searchId !== latestSearch) {
                return; // A newer search has started.
            }
            if (users.length === 0) {
                api.showStatus(results, 'empty',
                    'No users match “' + query + '”. Check the spelling and try again.');
                return;
            }
            results.replaceChildren(api.userList(users, null, showActionError));
        } catch (err) {
            if (searchId === latestSearch) {
                api.showStatus(results, 'error', err.message);
            }
        }
    }

    form.addEventListener('submit', function (event) {
        event.preventDefault();
        const query = input.value.trim();
        if (query === '') {
            api.showStatus(results, 'error', 'Type a username to search for.');
            input.focus();
            return;
        }
        search(query);
    });
}());
