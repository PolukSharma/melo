// Temporary ranking simulation for frontend development.
// The Java ranking service will replace these calculations.

let rankingSession = null;

function startRanking(item, isRerank) {

    if (rankingSession !== null) {

        showMessage(
            "Finish or cancel the current ranking first.",
            "error"
        );

        return;
    }

    rankingSession = {
        item: { ...item },
        isRerank: isRerank,
        tier: null,
        candidates: [],
        low: 0,
        high: 0,
        pendingIndex: -1,
        skippedIds: [],
        comparisons: 0,
        tiedItem: null
    };

    const container = document.getElementById("selectedItem");

    displayComparisonItem(container, item);

    showMessage("", "");

    document.getElementById("tierPanel").hidden = false;

    displayRankedList();

    document.getElementById("tierPanel")
        .scrollIntoView({ behavior: "smooth" });

    document.querySelector("#tierPanel button").focus();
}

function selectTier(tier) {

    if (rankingSession === null || rankingSession.tier !== null) {
        return;
    }

    rankingSession.tier = tier;

    const list = getRankedList(rankingSession.item.itemType);

    // Exclude the item being re-ranked from comparisons.

    rankingSession.candidates = list.filter(function (item) {

        return item.tier === tier
            && item.itemId !== rankingSession.item.itemId;
    });

    rankingSession.low = 0;

    rankingSession.high = rankingSession.candidates.length;

    document.getElementById("tierPanel").hidden = true;

    showNextPair();
}

function showNextPair() {

    const session = rankingSession;

    if (session === null) {
        return;
    }

    if (session.low >= session.high) {

        finishRanking();
        return;
    }

    const middle = Math.floor(
        (session.low + session.high) / 2
    );

    let nextIndex = -1;
    let shortestDistance = Infinity;

    for (let i = session.low; i < session.high; i++) {

        const item = session.candidates[i];

        if (!session.skippedIds.includes(item.itemId)) {

            const distance = Math.abs(i - middle);

            if (distance < shortestDistance) {

                shortestDistance = distance;
                nextIndex = i;
            }
        }
    }

    if (nextIndex === -1) {

        finishRanking();
        return;
    }

    session.pendingIndex = nextIndex;

    const otherItem = session.candidates[nextIndex];

    displayComparisonItem(
        document.getElementById("newItemCard"),
        session.item,
        "new"
    );

    displayComparisonItem(
        document.getElementById("otherItemCard"),
        otherItem,
        "other"
    );

    document.getElementById("comparisonProgress").textContent =
        "Comparison " + (session.comparisons + 1);

    document.getElementById("comparisonPanel").hidden = false;

    document.getElementById("comparisonPanel")
        .scrollIntoView({ behavior: "smooth" });

    document.querySelector("#newItemCard button").focus();
}

function displayComparisonItem(container, item, choice) {

    container.innerHTML = "";

    container.appendChild(createCover(item));

    const title = document.createElement("h3");
    title.textContent = item.title;

    const artist = document.createElement("p");
    artist.className = "muted";
    artist.textContent = item.artist;

    container.appendChild(title);
    container.appendChild(artist);

    if (choice) {

        const button = document.createElement("button");

        button.className = "btn btn-primary";
        button.textContent = "Prefer this";

        button.setAttribute(
            "aria-label",
            "Prefer " + item.title
        );

        button.addEventListener("click", function () {
            answerComparison(choice);
        });

        container.appendChild(button);
    }
}

function answerComparison(choice) {

    const session = rankingSession;

    if (session === null || session.pendingIndex < 0) {
        return;
    }

    if (choice === "new") {

        session.high = session.pendingIndex;

    } else if (choice === "other") {

        session.low = session.pendingIndex + 1;

    } else if (choice === "tie") {

        session.tiedItem =
            session.candidates[session.pendingIndex];

        session.low = session.pendingIndex + 1;

        finishRanking();
        return;

    } else {

        return;
    }

    session.comparisons++;

    showNextPair();
}

function skipComparison() {

    const session = rankingSession;

    if (session === null || session.pendingIndex < 0) {
        return;
    }

    const skippedItem =
        session.candidates[session.pendingIndex];

    session.skippedIds.push(skippedItem.itemId);

    session.comparisons++;

    showNextPair();
}

function finishRanking() {

    const session = rankingSession;

    if (session === null) {
        return;
    }

    const item = session.item;

    item.tier = session.tier;

    delete item.tiedWith;

    const list = getRankedList(item.itemType);

    const previousList = list.slice();

    // Remove the original item only after comparisons finish.

    if (session.isRerank) {

        const oldIndex = list.findIndex(function (entry) {
            return entry.itemId === item.itemId;
        });

        if (oldIndex !== -1) {
            list.splice(oldIndex, 1);
        }
    }

    const tierOrder = {
        liked: 0,
        okay: 1,
        disliked: 2
    };

    let position = 0;

    // Find the beginning of the selected tier.

    while (position < list.length &&
           tierOrder[list[position].tier] < tierOrder[item.tier]) {

        position++;
    }

    position += session.low;

    if (session.tiedItem !== null) {

        item.tiedWith = session.tiedItem.itemId;
    }

    list.splice(position, 0, item);

    // Restore the previous list if saving fails.

    if (!saveRankings()) {

        list.splice(0, list.length, ...previousList);

        closeRankingPanels();

        changeFilter(item.itemType);

        refreshSearch();

        showMessage(
            "Unable to save. Your previous rankings were restored.",
            "error"
        );

        return;
    }

    closeRankingPanels();

    changeFilter(item.itemType);

    refreshSearch();

    if (session.isRerank) {

        showMessage(
            item.title + " was re-ranked.",
            "success"
        );

    } else {

        showMessage(
            item.title + " was added to your rankings.",
            "success"
        );
    }
}

function cancelRanking() {

    closeRankingPanels();

    displayRankedList();

    showMessage("Ranking canceled.", "");
}

function closeRankingPanels() {

    rankingSession = null;

    document.getElementById("tierPanel").hidden = true;

    document.getElementById("comparisonPanel").hidden = true;
}