/*
 * Profile page (Member 5): header, follow, edit, privacy, ranked lists, Compare,
 * and follower/following lists. profile.html shows your own profile;
 * profile.html?userId=12 shows someone else's.
 */
(function () {
    'use strict';

    const api = window.MeloSocial;
    const requestedId = new URLSearchParams(window.location.search).get('userId');

    const header = document.getElementById('profile-header');
    const actionError = document.getElementById('profile-action-error');
    const editSection = document.getElementById('profile-edit');
    const editForm = document.getElementById('profile-edit-form');
    const usernameInput = document.getElementById('profile-username');
    const privacyToggle = document.getElementById('profile-privacy-toggle');
    const privacyState = document.getElementById('profile-privacy-state');
    const editStatus = document.getElementById('profile-edit-status');
    const editError = document.getElementById('profile-edit-error');
    const rankingsSection = document.getElementById('profile-rankings-section');
    const rankings = document.getElementById('profile-rankings');
    const tabs = Array.from(document.querySelectorAll('.profile-tab'));
    const compareSection = document.getElementById('profile-compare');
    const compareTitle = document.getElementById('profile-compare-title');
    const compareResults = document.getElementById('profile-compare-results');
    const peopleSection = document.getElementById('profile-people');
    const peopleTitle = document.getElementById('profile-people-title');
    const peopleList = document.getElementById('profile-people-list');

    const state = { profile: null, type: 'song' };

    function showActionError(message) {
        actionError.textContent = message;
        actionError.hidden = false;
    }

    function clearActionError() {
        actionError.textContent = '';
        actionError.hidden = true;
    }

    function plural(count, one, many) {
        return count + ' ' + (count === 1 ? one : many);
    }

    function countButton(label, kind) {
        const button = api.el('button', 'profile-count', label);
        button.type = 'button';
        button.addEventListener('click', function () {
            loadPeople(kind);
        });
        return button;
    }

    function renderHeader(profile) {
        header.replaceChildren();
        const titleRow = api.el('div', 'profile-title-row');
        titleRow.appendChild(api.el('h1', 'profile-name', profile.username));
        titleRow.appendChild(api.el('span', 'profile-badge',
            profile.isPublic ? 'Public' : 'Followers only'));
        header.appendChild(titleRow);

        const counts = api.el('p', 'profile-counts');
        const followers = plural(profile.followerCount, 'follower', 'followers');
        const following = profile.followingCount + ' following';
        if (profile.canViewRankings) {
            counts.appendChild(countButton(followers, 'followers'));
            counts.appendChild(countButton(following, 'following'));
        } else {
            counts.appendChild(api.el('span', 'profile-count', followers));
            counts.appendChild(api.el('span', 'profile-count', following));
        }
        header.appendChild(counts);

        if (!profile.isSelf) {
            const actions = api.el('div', 'profile-actions');
            actions.appendChild(api.followButton(profile, function () {
                // Following can unlock a Followers-only list, so reload everything.
                loadProfile();
            }, showActionError));
            if (profile.canViewRankings) {
                const compare = api.el('button', 'btn btn-secondary', 'Compare');
                compare.type = 'button';
                compare.addEventListener('click', loadCompare);
                actions.appendChild(compare);
            }
            header.appendChild(actions);
        }
    }

    function renderEdit(profile) {
        editSection.hidden = !profile.isSelf;
        if (!profile.isSelf) {
            return;
        }
        usernameInput.value = profile.username;
        privacyToggle.setAttribute('aria-pressed', profile.isPublic ? 'false' : 'true');
        privacyState.textContent = profile.isPublic ? 'Off' : 'On';
    }

    function setEditMessage(success, error) {
        editStatus.textContent = success || '';
        editError.textContent = error || '';
        editError.hidden = !error;
    }

    function rankingRow(item) {
        const row = api.el('li', 'profile-rank-row');
        row.appendChild(api.el('span', 'profile-rank-number', item.rank));
        row.appendChild(api.coverImage(item.albumArtUrl, item.title));
        const text = api.el('div', 'profile-rank-text');
        text.appendChild(api.el('span', 'profile-rank-title', item.title));
        const details = item.releaseYear ? item.artist + ' · ' + item.releaseYear : item.artist;
        text.appendChild(api.el('span', 'profile-rank-artist', details));
        row.appendChild(text);
        return row;
    }

    async function loadRankings() {
        const profile = state.profile;
        const noun = state.type === 'song' ? 'songs' : 'albums';
        if (!profile.canViewRankings) {
            api.showStatus(rankings, 'empty', profile.username
                + ' shares their rankings with followers only. Follow them to see their lists.');
            return;
        }
        api.showStatus(rankings, 'loading', 'Loading…');
        const requestedType = state.type;
        try {
            const items = await api.get('api/profile/rankings',
                { userId: profile.userId, type: requestedType });
            if (requestedType !== state.type) {
                return; // The user switched tabs while this was loading.
            }
            if (items.length === 0) {
                api.showStatus(rankings, 'empty', profile.isSelf
                    ? 'You have not ranked any ' + noun + ' yet. Start on the Ranking page.'
                    : profile.username + ' has not ranked any ' + noun + ' yet.');
                return;
            }
            const list = api.el('ol', 'profile-rank-list');
            list.setAttribute('aria-label', profile.username + '’s ' + noun);
            items.forEach(function (item) {
                list.appendChild(rankingRow(item));
            });
            rankings.replaceChildren(list);
        } catch (err) {
            if (requestedType === state.type) {
                api.showStatus(rankings, 'error', err.message);
            }
        }
    }

    function compareTable(caption, items, otherName) {
        const table = api.el('table', 'profile-compare-table');
        table.appendChild(api.el('caption', null, caption));
        const head = api.el('thead');
        const headRow = api.el('tr');
        ['Item', 'Your rank', otherName + '’s rank'].forEach(function (label) {
            const cell = api.el('th', null, label);
            cell.scope = 'col';
            headRow.appendChild(cell);
        });
        head.appendChild(headRow);
        table.appendChild(head);
        const body = api.el('tbody');
        items.forEach(function (item) {
            const row = api.el('tr');
            const itemCell = api.el('th');
            itemCell.scope = 'row';
            const itemBox = api.el('div', 'profile-compare-item');
            itemBox.appendChild(api.coverImage(item.albumArtUrl, item.title));
            const itemText = api.el('div', 'profile-rank-text');
            itemText.appendChild(api.el('span', 'profile-compare-title', item.title));
            itemText.appendChild(api.el('span', 'profile-compare-artist', item.artist));
            itemBox.appendChild(itemText);
            itemCell.appendChild(itemBox);
            row.appendChild(itemCell);
            row.appendChild(api.el('td', null, '#' + item.myRank));
            row.appendChild(api.el('td', null, '#' + item.theirRank));
            body.appendChild(row);
        });
        table.appendChild(body);
        return table;
    }

    async function loadCompare() {
        const profile = state.profile;
        compareSection.hidden = false;
        compareTitle.textContent = 'In common with ' + profile.username;
        api.showStatus(compareResults, 'loading', 'Loading…');
        compareTitle.focus();
        try {
            const result = await api.get('api/social/compare', { userId: profile.userId });
            compareResults.replaceChildren();
            if (result.songs.length === 0 && result.albums.length === 0) {
                api.showStatus(compareResults, 'empty', 'You and ' + profile.username
                    + ' have not ranked any of the same songs or albums yet.');
                return;
            }
            const name = result.otherUser.username;
            if (result.songs.length > 0) {
                compareResults.appendChild(compareTable(
                    plural(result.songs.length, 'shared song', 'shared songs'), result.songs, name));
            }
            if (result.albums.length > 0) {
                compareResults.appendChild(compareTable(
                    plural(result.albums.length, 'shared album', 'shared albums'), result.albums, name));
            }
        } catch (err) {
            api.showStatus(compareResults, 'error', err.message);
        }
    }

    async function loadPeople(kind) {
        const profile = state.profile;
        const isFollowers = kind === 'followers';
        peopleSection.hidden = false;
        if (profile.isSelf) {
            peopleTitle.textContent = isFollowers ? 'Your followers' : 'People you follow';
        } else {
            peopleTitle.textContent = isFollowers
                ? 'Followers of ' + profile.username
                : 'People ' + profile.username + ' follows';
        }
        api.showStatus(peopleList, 'loading', 'Loading…');
        peopleTitle.focus();
        try {
            const users = await api.get('api/social/' + kind, { userId: profile.userId });
            if (users.length === 0) {
                api.showStatus(peopleList, 'empty', isFollowers
                    ? 'No followers yet.'
                    : 'Not following anyone yet. Find people on the Friends page.');
                return;
            }
            peopleList.replaceChildren(api.userList(users, function () {
                if (profile.isSelf) {
                    refreshHeader();
                }
            }, showActionError));
        } catch (err) {
            api.showStatus(peopleList, 'error', err.message);
        }
    }

    /** Reloads only the header, so counts update without closing open sections. */
    async function refreshHeader() {
        try {
            state.profile = await api.get('api/profile', { userId: state.profile.userId });
            renderHeader(state.profile);
        } catch (err) {
            showActionError(err.message);
        }
    }

    async function loadProfile() {
        clearActionError();
        try {
            const profile = await api.get('api/profile', requestedId ? { userId: requestedId } : {});
            state.profile = profile;
            document.title = profile.username + ' · Melo';
            renderHeader(profile);
            renderEdit(profile);
            rankingsSection.hidden = false;
            compareSection.hidden = true;
            peopleSection.hidden = true;
            loadRankings();
        } catch (err) {
            api.showStatus(header, 'error', err.message);
            editSection.hidden = true;
            rankingsSection.hidden = true;
        }
    }

    tabs.forEach(function (tab) {
        tab.addEventListener('click', function () {
            state.type = tab.dataset.type;
            tabs.forEach(function (other) {
                other.setAttribute('aria-pressed', other === tab ? 'true' : 'false');
            });
            loadRankings();
        });
    });

    editForm.addEventListener('submit', async function (event) {
        event.preventDefault();
        const username = usernameInput.value.trim();
        const length = Array.from(username).length;
        if (length < 3 || length > 20) {
            setEditMessage('', 'Username must be 3–20 characters.');
            usernameInput.focus();
            return;
        }
        setEditMessage('Saving…', '');
        try {
            state.profile = await api.post('api/profile/update', { username: username });
            renderHeader(state.profile);
            renderEdit(state.profile);
            document.title = state.profile.username + ' · Melo';
            setEditMessage('Username saved.', '');
        } catch (err) {
            setEditMessage('', err.message);
        }
    });

    privacyToggle.addEventListener('click', async function () {
        const makePublic = !state.profile.isPublic;
        privacyToggle.disabled = true;
        setEditMessage('Saving…', '');
        try {
            state.profile = await api.post('api/profile/visibility', { isPublic: makePublic });
            renderHeader(state.profile);
            renderEdit(state.profile);
            setEditMessage(makePublic
                ? 'Your rankings are now public.'
                : 'Your rankings are now visible to followers only.', '');
        } catch (err) {
            setEditMessage('', err.message);
        } finally {
            privacyToggle.disabled = false;
        }
    });

    loadProfile();
}());
