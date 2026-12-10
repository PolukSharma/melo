document.addEventListener("DOMContentLoaded", async function () {
    const navigation = document.getElementById("navigation");

    if (!navigation) {
        return;
    }

    // Guests (not signed in) can only open the public Community Chart; every other page redirects
    // them to login. So only that page needs a session check; the rest render the full menu at once.
    // If the check fails, fall back to the full menu: the server still protects every page and endpoint.
    const currentPage = window.location.pathname.split("/").pop();
    let guest = false;
    if (currentPage === "community-chart.html") {
        try {
            const response = await fetch("api/auth/session", {credentials: "same-origin", cache: "no-store"});
            const payload = await response.json();
            guest = response.ok && payload.data && payload.data.authenticated === false;
        } catch (error) {
            guest = false;
        }
    }

    if (guest) {
        document.documentElement.dataset.guest = "true";
        navigation.innerHTML = `
        <a class="skip" href="#main-content">Skip to content</a>
        <nav class="navbar" aria-label="Main navigation">
          <div class="nav-inner">
            <a class="logo" href="community-chart.html" aria-label="Melo home"><span class="logo-mark" aria-hidden="true"><i></i><i></i><i></i></span><span>melo</span></a>

            <div class="nav-links">
                <a class="nav-link" href="community-chart.html">Charts</a>
                <a class="nav-link" href="login.html">Log in</a>
                <a class="logout-button" href="register.html">Create account</a>
            </div>
          </div>
        </nav>
        <p class="guest-banner" role="status">You're browsing as a guest. <a href="login.html">Log in</a> or <a href="register.html">create an account</a> to rank music, search, follow friends, and more.</p>
    `;
    } else {
        navigation.innerHTML = `
        <a class="skip" href="#main-content">Skip to content</a>
        <nav class="navbar" aria-label="Main navigation">
          <div class="nav-inner">
            <a class="logo" href="ranking.html" aria-label="Melo home"><span class="logo-mark" aria-hidden="true"><i></i><i></i><i></i></span><span>melo</span></a>

            <div class="nav-links">
                <a class="nav-link" href="ranking.html">Ranking</a>
                <a class="nav-link" href="friends.html">Friends</a>
                <a class="nav-link" href="explore.html">Explore</a>
                <a class="nav-link" href="community-chart.html">Charts</a>
                <a class="nav-link" href="playlist.html">Playlist</a>
                <a class="nav-link" href="profile.html">Profile</a>

                <button class="logout-button" id="logoutButton">
                    Log out
                </button>
            </div>
          </div>
        </nav>
    `;
    }

    document.querySelectorAll(".nav-link").forEach(function (link) {
        if (link.getAttribute("href") === currentPage) {
            link.classList.add("active");
            link.setAttribute("aria-current", "page");
        }
    });

    const logoutButton = document.getElementById("logoutButton");
    if (logoutButton) {
        logoutButton.addEventListener("click", logout);
    }
    document.dispatchEvent(new CustomEvent("melo:nav-ready", {detail: {guest}}));
});

async function logout() {
    const button = document.getElementById("logoutButton");
    button.disabled = true;
    try {
        const api = await import("./api.js");
        await api.logout();
    } catch (error) {
        button.disabled = false;
        alert(error.message || "Unable to log out. Please try again.");
    }
}
