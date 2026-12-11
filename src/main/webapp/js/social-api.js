/*
 * Shared helpers for the profile and friends pages (Member 5).
 * Exposes window.MeloSocial. Builds DOM with createElement/textContent only.
 */
(function () {
    'use strict';

    const GENERIC_ERROR = 'Something went wrong. Please try again.';

    class ApiError extends Error {
        constructor(message, status, code) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }

    async function request(url, options) {
        let response;
        try {
            response = await fetch(url, Object.assign({ credentials: 'same-origin' }, options));
        } catch (networkError) {
            throw new ApiError('Could not reach Melo. Check your connection and try again.', 0,
                'NETWORK');
        }
        if (response.status === 401) {
            window.location.href = 'login.html';
            throw new ApiError('Please log in to continue.', 401, 'UNAUTHORIZED');
        }
        let body = null;
        try {
            body = await response.json();
        } catch (parseError) {
            body = null;
        }
        if (!body || body.ok !== true) {
            const error = body && body.error ? body.error : {};
            throw new ApiError(error.message || GENERIC_ERROR, response.status,
                error.code || 'SERVER_ERROR');
        }
        return body.data;
    }

    function get(path, params) {
        const query = new URLSearchParams(params || {}).toString();
        return request(query ? path + '?' + query : path, {
            headers: { Accept: 'application/json' }
        });
    }

    // POSTs must carry the session's CSRF token (SocialHttp rejects them otherwise).
    let csrfToken = null;

    async function loadCsrfToken(force) {
        if (csrfToken && !force) {
            return csrfToken;
        }
        try {
            const response = await fetch('api/auth/session', {
                credentials: 'same-origin',
                cache: 'no-store',
                headers: { Accept: 'application/json' }
            });
            const body = await response.json();
            csrfToken = body && body.data && body.data.csrfToken ? body.data.csrfToken : null;
        } catch (ignored) {
            csrfToken = null;
        }
        return csrfToken;
    }

    async function post(path, data, retried) {
        const token = await loadCsrfToken(false);
        const headers = { Accept: 'application/json', 'Content-Type': 'application/json' };
        if (token) {
            headers['X-CSRF-Token'] = token;
        }
        try {
            return await request(path, {
                method: 'POST',
                headers: headers,
                body: JSON.stringify(data)
            });
        } catch (error) {
            if (!retried && error.code === 'CSRF_INVALID') {
                await loadCsrfToken(true);
                return post(path, data, true);
            }
            throw error;
        }
    }

    function el(tag, className, text) {
        const node = document.createElement(tag);
        if (className) {
            node.className = className;
        }
        if (text !== undefined && text !== null) {
            node.textContent = String(text);
        }
        return node;
    }

    /** Replaces a container's content with a loading, empty, or error message. */
    function showStatus(container, kind, message) {
        container.replaceChildren();
        const node = el('p', 'social-status social-status--' + kind, message);
        if (kind === 'error') {
            node.setAttribute('role', 'alert');
        }
        container.appendChild(node);
    }

    function profileHref(userId) {
        return 'profile.html?userId=' + encodeURIComponent(userId);
    }

    function profileLink(user) {
        const link = el('a', 'social-user-link', user.username);
        link.href = profileHref(user.userId);
        return link;
    }

    /** Only http(s) cover URLs are used; anything else falls back to a placeholder. */
    function coverImage(url, title) {
        if (typeof url === 'string' && /^https?:\/\//i.test(url)) {
            const img = el('img', 'social-cover');
            img.src = url;
            img.alt = 'Cover art for ' + title;
            img.loading = 'lazy';
            img.width = 56;
            img.height = 56;
            return img;
        }
        const placeholder = el('span', 'social-cover social-cover--empty');
        placeholder.setAttribute('aria-hidden', 'true');
        return placeholder;
    }

    function setFollowState(button, username, isFollowing) {
        button.textContent = isFollowing ? 'Unfollow' : 'Follow';
        button.setAttribute('aria-pressed', isFollowing ? 'true' : 'false');
        button.setAttribute('aria-label', (isFollowing ? 'Unfollow ' : 'Follow ') + username);
        button.dataset.following = isFollowing ? 'true' : 'false';
    }

    /**
     * A Follow/Unfollow toggle. onChange(result) runs after a successful change with
     * {userId, isFollowing, followerCount}; onError(message) runs when it fails.
     */
    function followButton(user, onChange, onError) {
        const button = el('button', 'social-follow-btn');
        button.type = 'button';
        setFollowState(button, user.username, user.isFollowing);
        button.addEventListener('click', async function () {
            const following = button.dataset.following === 'true';
            button.disabled = true;
            try {
                const result = await post(following ? 'api/social/unfollow' : 'api/social/follow',
                    { userId: user.userId });
                setFollowState(button, user.username, result.isFollowing);
                if (onChange) {
                    onChange(result);
                }
            } catch (err) {
                if (onError) {
                    onError(err.message);
                }
            } finally {
                button.disabled = false;
            }
        });
        return button;
    }

    /** A list of users with profile links and follow buttons (none for the viewer). */
    function userList(users, onChange, onError) {
        const list = el('ul', 'social-user-list');
        users.forEach(function (user) {
            const item = el('li', 'social-user-row');
            item.appendChild(profileLink(user));
            if (!user.isSelf) {
                item.appendChild(followButton(user, onChange, onError));
            }
            list.appendChild(item);
        });
        return list;
    }

    window.MeloSocial = {
        ApiError: ApiError,
        get: get,
        post: post,
        el: el,
        showStatus: showStatus,
        profileHref: profileHref,
        profileLink: profileLink,
        coverImage: coverImage,
        followButton: followButton,
        userList: userList
    };
}());
