let playlistSequence = 0;
document.addEventListener("DOMContentLoaded", loadPlaylist);
window.addEventListener("pageshow", event => { if (event.persisted) loadPlaylist(); });
window.addEventListener("focus", loadPlaylist);

async function loadPlaylist() {
    const sequence = ++playlistSequence;
    const message = document.getElementById("playlistMessage");
    message.textContent = "Loading your playlist…";
    try {
        const api = await import("./api.js");
        const songs = await api.request("api/playlist");
        if (sequence !== playlistSequence) return;
        if (!Array.isArray(songs)) throw new Error("Unable to read your playlist.");
        displayPlaylist(songs);
        message.textContent = "";
    } catch (error) {
        if (sequence !== playlistSequence) return;
        document.getElementById("playlistTable").hidden = true;
        document.getElementById("playlistEmpty").hidden = true;
        document.getElementById("playlistList").replaceChildren();
        document.getElementById("playlistCount").textContent = "Playlist unavailable";
        message.className = "error-message";
        message.textContent = error.message;
    }
}

function displayPlaylist(playlist) {

    const container = document.getElementById("playlistList");
    const table = document.getElementById("playlistTable");
    const empty = document.getElementById("playlistEmpty");

    container.innerHTML = "";

    document.getElementById("playlistCount").textContent =
        playlist.length + (playlist.length === 1 ? " song" : " songs");

    if (playlist.length === 0) {

        table.hidden = true;
        empty.hidden = false;

        return;
    }

    table.hidden = false;
    empty.hidden = true;

    playlist.forEach(function (song, index) {

        const row = document.createElement("div");

        row.className = "playlist-row";

        // Ranking position

        const rank = document.createElement("span");

        rank.className = "playlist-rank";
        rank.textContent = index + 1;

        // Song information

        const songContainer = document.createElement("div");

        songContainer.className = "playlist-song";

        songContainer.appendChild(createPlaylistCover(song));

        const info = document.createElement("div");

        info.className = "playlist-song-info";

        const title = document.createElement("h3");

        title.textContent = song.title;

        const artist = document.createElement("p");

        artist.className = "muted";
        artist.textContent = song.artist;

        info.appendChild(title);
        info.appendChild(artist);

        songContainer.appendChild(info);

        // Album name

        const album = document.createElement("span");

        album.className = "playlist-album";
        album.textContent = song.album || "—";

        // Ranking tier

        const tier = document.createElement("span");

        tier.className = "playlist-tier";

        if (song.tier === "liked"
            || song.tier === "okay"
            || song.tier === "disliked") {

            tier.classList.add(song.tier);
        }

        tier.textContent = song.tier || "—";

        // Add the completed row.

        row.appendChild(rank);
        row.appendChild(songContainer);
        row.appendChild(album);
        row.appendChild(tier);

        container.appendChild(row);
    });
}

function createPlaylistCover(song) {

    const placeholder = document.createElement("div");

    placeholder.className =
        "playlist-cover playlist-placeholder";

    placeholder.textContent = "♫";

    placeholder.setAttribute("aria-hidden", "true");

    if (!song.albumArtUrl) {
        return placeholder;
    }

    const image = document.createElement("img");

    image.className = "playlist-cover";
    image.src = song.albumArtUrl;
    image.alt = song.title + " cover art";

    image.addEventListener("error", function () {

        image.replaceWith(placeholder);
    });

    return image;
}
