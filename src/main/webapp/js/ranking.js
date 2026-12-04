// Sample music used until the search backend is connected.

const sampleMusic = [
    {
        itemId: 101,
        title: "Numb",
        artist: "Linkin Park",
        album: "Meteora",
        releaseYear: 2003,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 102,
        title: "In the End",
        artist: "Linkin Park",
        album: "Hybrid Theory",
        releaseYear: 2000,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 103,
        title: "The Red",
        artist: "Chevelle",
        album: "Wonder What's Next",
        releaseYear: 2002,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 104,
        title: "Send the Pain Below",
        artist: "Chevelle",
        album: "Wonder What's Next",
        releaseYear: 2002,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 105,
        title: "Sweater Weather",
        artist: "The Neighbourhood",
        album: "I Love You.",
        releaseYear: 2013,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 106,
        title: "Afraid",
        artist: "The Neighbourhood",
        album: "I Love You.",
        releaseYear: 2013,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 107,
        title: "Animal I Have Become",
        artist: "Three Days Grace",
        album: "One-X",
        releaseYear: 2006,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 108,
        title: "Never Too Late",
        artist: "Three Days Grace",
        album: "One-X",
        releaseYear: 2006,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 109,
        title: "Change (In the House of Flies)",
        artist: "Deftones",
        album: "White Pony",
        releaseYear: 2000,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 110,
        title: "Sextape",
        artist: "Deftones",
        album: "Diamond Eyes",
        releaseYear: 2010,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 111,
        title: "The Diary of Jane",
        artist: "Breaking Benjamin",
        album: "Phobia",
        releaseYear: 2006,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 112,
        title: "Breath",
        artist: "Breaking Benjamin",
        album: "Phobia",
        releaseYear: 2006,
        itemType: "song",
        albumArtUrl: ""
    },
    {
        itemId: 113,
        title: "Meteora",
        artist: "Linkin Park",
        album: "Meteora",
        releaseYear: 2003,
        itemType: "album",
        albumArtUrl: ""
    },
    {
        itemId: 114,
        title: "Wonder What's Next",
        artist: "Chevelle",
        album: "Wonder What's Next",
        releaseYear: 2002,
        itemType: "album",
        albumArtUrl: ""
    },
    {
        itemId: 115,
        title: "I Love You.",
        artist: "The Neighbourhood",
        album: "I Love You.",
        releaseYear: 2013,
        itemType: "album",
        albumArtUrl: ""
    },
    {
        itemId: 116,
        title: "One-X",
        artist: "Three Days Grace",
        album: "One-X",
        releaseYear: 2006,
        itemType: "album",
        albumArtUrl: ""
    },
    {
        itemId: 117,
        title: "White Pony",
        artist: "Deftones",
        album: "White Pony",
        releaseYear: 2000,
        itemType: "album",
        albumArtUrl: ""
    },
    {
        itemId: 118,
        title: "Phobia",
        artist: "Breaking Benjamin",
        album: "Phobia",
        releaseYear: 2006,
        itemType: "album",
        albumArtUrl: ""
    }
];

let rankedSongs = [];
let rankedAlbums = [];

let currentType = "song";
let draggedIndex = -1;

document.addEventListener("DOMContentLoaded", function () {

    loadRankings();

    document.getElementById("searchForm")
        .addEventListener("submit", function (event) {
            event.preventDefault();
            searchMusic();
        });

    document.getElementById("songsButton")
        .addEventListener("click", function () {
            changeFilter("song");
        });

    document.getElementById("albumsButton")
        .addEventListener("click", function () {
            changeFilter("album");
        });

    displayRankedList();
});

// Temporary browser storage.
// This will be replaced by database requests.

function loadRankings() {

    try {
        rankedSongs = JSON.parse(
            localStorage.getItem("meloDemoSongs") || "[]"
        );

        rankedAlbums = JSON.parse(
            localStorage.getItem("meloDemoAlbums") || "[]"
        );

    } catch (error) {
        rankedSongs = [];
        rankedAlbums = [];
        showMessage("Unable to load saved rankings.", "error");
    }
}

function saveRankings() {

    try {

        localStorage.setItem(
            "meloDemoSongs",
            JSON.stringify(rankedSongs)
        );

        localStorage.setItem(
            "meloDemoAlbums",
            JSON.stringify(rankedAlbums)
        );

        return true;

    } catch (error) {

        showMessage("Unable to save rankings.", "error");
        return false;
    }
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

// Music search

function searchMusic() {

    const query = document.getElementById("searchInput")
        .value.trim().toLowerCase();

    if (query === "") {

        document.getElementById("searchResults").innerHTML = "";

        document.getElementById("searchMessage").textContent =
            "Enter a song, album, or artist.";

        return;
    }

    const results = sampleMusic.filter(function (item) {

        return item.title.toLowerCase().includes(query)
            || item.artist.toLowerCase().includes(query)
            || item.album.toLowerCase().includes(query);
    });

    displaySearchResults(results);
}

function refreshSearch() {

    if (document.getElementById("searchInput").value.trim()) {
        searchMusic();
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

function addItem(item) {

    if (isRanked(item)) {
        return;
    }

    startRanking(item, false);
}

// Ranked list display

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
        list.length + " ranked";

    if (list.length === 0) {

        const message = document.createElement("div");

        message.className = "empty-state";
        message.textContent =
            "No ranked " + currentType + "s yet. Search to get started.";

        container.appendChild(message);

        return;
    }

    list.forEach(function (item, index) {

        const row = document.createElement("div");

        row.className = "ranked-item";
        row.draggable = rankingSession === null;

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
        tier.textContent = item.tier || "";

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

        const busy = rankingSession !== null;

        upButton.disabled = busy || index === 0
            || list[index - 1].tier !== item.tier;

        downButton.disabled = busy || index === list.length - 1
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

// Drag and drop

function addDragEvents(row, index) {

    row.addEventListener("dragstart", function (event) {

        if (rankingSession !== null) {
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

function moveItem(fromIndex, toIndex) {

    if (rankingSession !== null) {
        return;
    }

    const list = getRankedList(currentType);

    if (fromIndex < 0 || toIndex < 0
        || fromIndex >= list.length
        || toIndex >= list.length
        || fromIndex === toIndex) {

        return;
    }

    // Keep tier order consistent until the team
    // agrees on moving items across tiers.

    if (list[fromIndex].tier !== list[toIndex].tier) {

        showMessage(
            "Use Re-rank to move an item to a different tier.",
            "error"
        );

        return;
    }

    const previousList = list.slice();

    const item = list.splice(fromIndex, 1)[0];

    list.splice(toIndex, 0, item);

    if (!saveRankings()) {

        list.splice(0, list.length, ...previousList);

        displayRankedList();

        return;
    }

    displayRankedList();

    showMessage("Ranking updated.", "success");
}

// Remove and re-rank

function removeItem(item) {

    if (rankingSession !== null) {
        return;
    }

    const confirmed = confirm(
        "Remove " + item.title + " from your rankings?"
    );

    if (!confirmed) {
        return;
    }

    const list = getRankedList(item.itemType);

    const index = list.findIndex(function (rankedItem) {
        return rankedItem.itemId === item.itemId;
    });

    if (index === -1) {
        return;
    }

    const removedItem = list.splice(index, 1)[0];

    if (!saveRankings()) {

        list.splice(index, 0, removedItem);

        displayRankedList();

        return;
    }

    displayRankedList();

    refreshSearch();

    showMessage(
        item.title + " was removed.",
        "success"
    );
}

function rerankItem(item) {

    if (rankingSession !== null) {
        return;
    }

    startRanking(item, true);
}