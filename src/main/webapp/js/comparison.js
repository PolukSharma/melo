// Comparison choices are sent to Java's RankingSession. Abandoning a flow writes nothing.
let rankingSession = null;

function startRanking(item, isRerank) {
    if (rankingSession !== null || mutationBusy) {
        showMessage("Finish or cancel the current ranking first.", "error"); return;
    }
    if (!rankingsLoaded) { showMessage("Refresh your rankings first.", "error"); return; }
    rankingSession = {item, isRerank, server: null};
    displayComparisonItem(document.getElementById("selectedItem"), item);
    showMessage("", "");
    document.getElementById("comparisonPanel").hidden = true;
    document.getElementById("tierPanel").hidden = false;
    displayRankedList();
    document.getElementById("tierPanel").scrollIntoView({behavior: "smooth"});
    document.querySelector("#tierPanel button").focus();
}

function comparisonBusy(busy) {
    mutationBusy = busy;
    document.querySelectorAll("#tierPanel button, #comparisonPanel button").forEach(button => { button.disabled = busy; });
    document.getElementById("refreshRankings").disabled = busy || rankingSession !== null;
    displayRankedList();
}

async function selectTier(tier) {
    if (!rankingSession || rankingSession.server || mutationBusy) return;
    comparisonBusy(true);
    try {
        const state = await rankingRequest("api/ranking/start", {method: "POST", body: {
            itemId: rankingSession.item.itemId, tier, rerank: rankingSession.isRerank
        }});
        await showServerStep(state);
    } catch (error) { await comparisonFailed(error); }
    finally { comparisonBusy(false); }
}

async function showServerStep(state) {
    if (state.finished) {
        rankingSession = null;
        hideComparison();
        try {
            await loadRankings(); refreshSearch();
            showMessage(state.item.title + " was ranked.", "success");
        } catch {
            rankingsLoaded = false;
            showMessage("Saved, but the updated list could not load. Use Refresh rankings.", "error");
        }
        return;
    }
    rankingSession.server = state;
    document.getElementById("tierPanel").hidden = true;
    document.getElementById("comparisonPanel").hidden = false;
    displayComparisonItem(document.getElementById("newItemCard"), state.item, "new");
    displayComparisonItem(document.getElementById("otherItemCard"), state.otherItem, "other");
    document.getElementById("comparisonProgress").textContent = "Comparison " + (state.step + 1);
    document.getElementById("comparisonPanel").scrollIntoView({behavior: "smooth"});
}

async function submitComparison(route, choice) {
    if (!rankingSession?.server || mutationBusy) return;
    const state = rankingSession.server;
    comparisonBusy(true);
    try {
        await showServerStep(await rankingRequest("api/ranking/" + route, {method: "POST", body: {
            sessionId: state.sessionId, step: state.step, ...(choice ? {choice} : {})
        }}));
    } catch (error) { await comparisonFailed(error); }
    finally { comparisonBusy(false); }
}

function answerComparison(choice) {
    const answers = {new: "NEW", other: "OTHER", tie: "TIE"};
    if (answers[choice]) return submitComparison("answer", answers[choice]);
}

function skipComparison() { return submitComparison("skip"); }

function hideComparison() {
    document.getElementById("tierPanel").hidden = true;
    document.getElementById("comparisonPanel").hidden = true;
}

async function comparisonFailed(error) {
    const id = rankingSession?.server?.sessionId;
    rankingSession = null; hideComparison();
    if (id) {
        try { await rankingRequest("api/ranking/cancel", {method: "POST", body: {sessionId: id}}); } catch { /* A new start supersedes an abandoned flow. */ }
    }
    try { await loadRankings(); } catch { rankingsLoaded = false; }
    showMessage(error.message, "error");
}

async function cancelRanking() {
    if (!rankingSession || mutationBusy) return;
    const id = rankingSession.server?.sessionId;
    rankingSession = null; hideComparison(); comparisonBusy(true);
    try {
        if (id) await rankingRequest("api/ranking/cancel", {method: "POST", body: {sessionId: id}});
        showMessage("Ranking cancelled.", "");
    } catch (error) { showMessage(error.message, "error"); }
    finally { comparisonBusy(false); }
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
