// The server owns rankings, comparisons, tiers and scores. Nothing is stored in browser storage.
const rankingApi = import("./api.js");
let rankedSongs = [];
let rankedAlbums = [];
let rankingsVersion = null;
let rankingsLoaded = false;
let mutationBusy = false;
let currentType = "song";
let draggedIndex = -1;
let searchSequence = 0;
let searchBy = "song";
const SEARCH_PLACEHOLDERS = {song: "Search song titles...", album: "Search album titles...", artist: "Search by artist name..."};

async function rankingRequest(path, options) {
    return (await rankingApi).request(path, options);
}

document.addEventListener("DOMContentLoaded", async function () {
    document.getElementById("searchForm").addEventListener("submit", function (event) {
        event.preventDefault(); searchMusic();
    });
    document.querySelectorAll("[data-search-by]").forEach(function (button) {
        button.addEventListener("click", () => setSearchBy(button.dataset.searchBy));
    });
    document.getElementById("songsButton").addEventListener("click", () => changeFilter("song"));
    document.getElementById("albumsButton").addEventListener("click", () => changeFilter("album"));
    document.getElementById("refreshRankings").addEventListener("click", refreshRankings);
    try {
        await loadRankings();
        const url = new URL(window.location.href);
        const itemId = url.searchParams.get("add");
        if (itemId !== null) {
            if (!/^[1-9][0-9]*$/.test(itemId)) throw new Error("The music item ID is invalid.");
            const item = await rankingRequest("api/item?itemId=" + encodeURIComponent(itemId));
            changeFilter(item.itemType);
            addItem(item);
            url.searchParams.delete("add");
            window.history.replaceState(null, "", url);
        }
    } catch (error) { showMessage(error.message, "error"); }
});

window.addEventListener("focus", function () {
    if (rankingSession === null && !mutationBusy) refreshRankings();
});

async function loadRankings() {
    const data = await rankingRequest("api/ranking");
    if (!data || !Array.isArray(data.songs) || !Array.isArray(data.albums) || !Number.isSafeInteger(data.version))
        throw new Error("Unable to read your rankings. Please refresh.");
    rankedSongs = data.songs;
    rankedAlbums = data.albums;
    rankingsVersion = data.version;
    rankingsLoaded = true;
    displayRankedList();
}

async function refreshRankings() {
    if (rankingSession !== null || mutationBusy) return;
    mutationBusy = true; displayRankedList();
    try { await loadRankings(); showMessage("", ""); }
    catch (error) { rankingsLoaded = false; showMessage(error.message, "error"); }
    finally { mutationBusy = false; displayRankedList(); }
}

async function searchMusic() {
    const sequence = ++searchSequence;
    const query = document.getElementById("searchInput").value.trim();
    const message = document.getElementById("searchMessage");
    document.getElementById("searchResults").replaceChildren();
    if (!query) { message.textContent = "Enter a song, album, or artist."; return; }
    message.textContent = "Searching…";
    try {
        const data = await rankingRequest("api/search?q=" + encodeURIComponent(query) + "&by=" + searchBy);
        if (sequence !== searchSequence) return;
        displaySearchResults(data.items);
        if (data.message) message.textContent = data.message;
    } catch (error) { if (sequence === searchSequence) message.textContent = error.message; }
}

function setSearchBy(by) {
    if (!SEARCH_PLACEHOLDERS[by] || by === searchBy) return;
    searchBy = by;
    document.querySelectorAll("[data-search-by]").forEach(function (button) {
        button.setAttribute("aria-pressed", String(button.dataset.searchBy === by));
    });
    const input = document.getElementById("searchInput");
    input.placeholder = SEARCH_PLACEHOLDERS[by];
    refreshSearch();
    input.focus();
}

function refreshSearch() {
    if (document.getElementById("searchInput").value.trim()) searchMusic();
}

function addItem(item) {
    if (!rankingsLoaded) { showMessage("Refresh your rankings before adding music.", "error"); return; }
    if (mutationBusy) return;
    if (isRanked(item)) { showMessage("This item is already ranked. Use Re-rank below.", ""); return; }
    startRanking(item, false);
}

async function mutateRanking(route, body, success) {
    mutationBusy = true; displayRankedList();
    let saved = false;
    try {
        await rankingRequest("api/ranking/" + route, {method: "POST", body});
        saved = true;
        await loadRankings();
        refreshSearch();
        showMessage(success, "success");
    } catch (error) {
        if (saved) {
            rankingsLoaded = false;
            showMessage("Saved, but the updated list could not load. Use Refresh rankings.", "error");
        } else {
            if (error.status === 409) {
                try { await loadRankings(); } catch { rankingsLoaded = false; }
            }
            showMessage(error.message, "error");
        }
    } finally { mutationBusy = false; displayRankedList(); }
}

async function moveItem(fromIndex, toIndex) {
    if (rankingSession !== null || mutationBusy || !rankingsLoaded) return;
    const list = getRankedList(currentType);
    if (fromIndex === toIndex || !list[fromIndex] || !list[toIndex]) return;
    if (!list[fromIndex].tier || list[fromIndex].tier !== list[toIndex].tier) {
        showMessage("Use Re-rank to move an item to a different tier.", "error"); return;
    }
    await mutateRanking("move", {itemId: list[fromIndex].itemId, position: toIndex + 1, version: rankingsVersion}, "Ranking updated.");
}

async function removeItem(item) {
    if (rankingSession !== null || mutationBusy || !rankingsLoaded) return;
    if (!confirm("Remove " + item.title + " from your rankings?")) return;
    await mutateRanking("remove", {itemId: item.itemId, version: rankingsVersion}, item.title + " was removed.");
}

function rerankItem(item) {
    if (!mutationBusy && rankingsLoaded) startRanking(item, true);
}

function getRankedList(type) {

    return type === "song" ? rankedSongs : rankedAlbums;
}

function showMessage(text, type) {

    const message = document.getElementById("rankingMessage");

    message.textContent = text;

    if (type === "error") {
        message.className = "error-message";
    } else if (type === "success") {
        message.className = "success-message";
    } else {
        message.className = "muted";
    }
}

function displaySearchResults(results) {

    const container = document.getElementById("searchResults");
    const message = document.getElementById("searchMessage");

    container.innerHTML = "";

    if (results.length === 0) {

        message.textContent =
            "No results found. Check your spelling.";

        return;
    }

    message.textContent = results.length + " result(s) found.";

    results.forEach(function (item) {

        const card = document.createElement("div");
        card.className = "music-card";

        card.appendChild(createCover(item));

        const title = document.createElement("h3");
        title.textContent = item.title;

        const artist = document.createElement("p");
        artist.className = "muted";
        artist.textContent = item.artist;

        const details = document.createElement("p");
        details.className = "item-type";
        details.textContent =
            item.itemType + " • " + item.releaseYear;

        const button = document.createElement("button");
        button.className = "btn btn-primary";

        if (isRanked(item)) {

            button.textContent = "Already ranked";
            button.disabled = true;

        } else {

            button.textContent = "Add to my list";

            button.addEventListener("click", function () {
                addItem(item);
            });
        }

        card.appendChild(title);
        card.appendChild(artist);
        card.appendChild(details);
        card.appendChild(button);

        container.appendChild(card);
    });
}

function createCover(item) {

    const placeholder = document.createElement("div");

    placeholder.className = "cover-art cover-placeholder";
    placeholder.textContent = "♫";
    placeholder.setAttribute("aria-hidden", "true");

    if (!item.albumArtUrl) {
        return placeholder;
    }

    const image = document.createElement("img");

    image.className = "cover-art";
    image.src = item.albumArtUrl;
    image.alt = item.title + " cover art";

    image.addEventListener("error", function () {
        image.replaceWith(placeholder);
    });

    return image;
}

function isRanked(item) {

    const list = getRankedList(item.itemType);

    return list.some(function (rankedItem) {
        return rankedItem.itemId === item.itemId;
    });
}

function changeFilter(type) {

    currentType = type;
    draggedIndex = -1;

    const songsButton = document.getElementById("songsButton");
    const albumsButton = document.getElementById("albumsButton");

    songsButton.className = type === "song"
        ? "btn btn-primary" : "btn btn-secondary";

    albumsButton.className = type === "album"
        ? "btn btn-primary" : "btn btn-secondary";

    songsButton.setAttribute("aria-pressed", type === "song");
    albumsButton.setAttribute("aria-pressed", type === "album");

    displayRankedList();
}

function displayRankedList() {

    const container = document.getElementById("rankedList");
    const list = getRankedList(currentType);

    container.innerHTML = "";

    document.getElementById("rankCount").textContent =
        rankingsLoaded ? list.length + " ranked" : "Not loaded";

    if (list.length === 0) {

        const message = document.createElement("div");

        message.className = "empty-state";
        message.textContent =
            rankingsLoaded ? "No ranked " + currentType + "s yet. Search to get started." : "Your rankings have not loaded. Use Refresh rankings to try again.";

        container.appendChild(message);

        return;
    }

    list.forEach(function (item, index) {

        const row = document.createElement("div");

        row.className = "ranked-item";
        row.draggable = rankingSession === null && !mutationBusy && rankingsLoaded;

        const rank = document.createElement("span");
        rank.className = "rank-number";
        rank.textContent = index + 1;

        const info = document.createElement("div");
        info.className = "item-info";

        const title = document.createElement("h3");
        title.textContent = item.title;

        const artist = document.createElement("p");
        artist.className = "muted";
        artist.textContent = item.artist;

        const tier = document.createElement("p");
        tier.className = "item-type";
        tier.textContent = item.tier ? item.tier + (item.score == null ? "" : " · " + Number(item.score).toFixed(1)) + (item.tieGroup == null ? "" : " · tied") : "Not yet rated";

        info.appendChild(title);
        info.appendChild(artist);
        info.appendChild(tier);

        const actions = document.createElement("div");
        actions.className = "rank-actions";

        const upButton = createActionButton(
            "↑",
            "Move " + item.title + " up",
            function () {
                moveItem(index, index - 1);
            }
        );

        const downButton = createActionButton(
            "↓",
            "Move " + item.title + " down",
            function () {
                moveItem(index, index + 1);
            }
        );

        const rerankButton = createActionButton(
            "Re-rank",
            "Re-rank " + item.title,
            function () {
                rerankItem(item);
            }
        );

        const removeButton = createActionButton(
            "Remove",
            "Remove " + item.title,
            function () {
                removeItem(item);
            }
        );

        removeButton.className = "btn btn-danger small-button";

        const busy = rankingSession !== null || mutationBusy || !rankingsLoaded;

        upButton.disabled = busy || !item.tier || index === 0
            || list[index - 1].tier !== item.tier;

        downButton.disabled = busy || !item.tier || index === list.length - 1
            || list[index + 1].tier !== item.tier;

        rerankButton.disabled = busy;
        removeButton.disabled = busy;

        actions.appendChild(upButton);
        actions.appendChild(downButton);
        actions.appendChild(rerankButton);
        actions.appendChild(removeButton);

        row.appendChild(rank);
        row.appendChild(createCover(item));
        row.appendChild(info);
        row.appendChild(actions);

        addDragEvents(row, index);

        container.appendChild(row);
    });
}

function createActionButton(text, label, action) {

    const button = document.createElement("button");

    button.className = "btn btn-secondary small-button";
    button.textContent = text;
    button.setAttribute("aria-label", label);

    button.addEventListener("click", action);

    return button;
}

function addDragEvents(row, index) {

    row.addEventListener("dragstart", function (event) {

        if (rankingSession !== null || mutationBusy || !rankingsLoaded) {
            event.preventDefault();
            return;
        }

        draggedIndex = index;

        event.dataTransfer.setData("text/plain", String(index));
        event.dataTransfer.effectAllowed = "move";

        row.classList.add("dragging");
    });

    row.addEventListener("dragover", function (event) {

        if (draggedIndex === -1) {
            return;
        }

        event.preventDefault();

        row.classList.add("drag-over");
    });

    row.addEventListener("dragleave", function () {

        row.classList.remove("drag-over");
    });

    row.addEventListener("drop", function (event) {

        event.preventDefault();

        row.classList.remove("drag-over");

        if (draggedIndex !== -1) {
            moveItem(draggedIndex, index);
        }

        draggedIndex = -1;
    });

    row.addEventListener("dragend", function () {

        draggedIndex = -1;

        document.querySelectorAll(".ranked-item")
            .forEach(function (element) {

                element.classList.remove("dragging");
                element.classList.remove("drag-over");
            });
    });
}
