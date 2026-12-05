document.addEventListener("DOMContentLoaded", function () {
    const navigation = document.getElementById("navigation");

    if (!navigation) {
        return;
    }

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
                <a class="nav-link" href="account.html">Account</a>

                <button class="logout-button" id="logoutButton">
                    Log out
                </button>
            </div>
          </div>
        </nav>
    `;

    const currentPage = window.location.pathname.split("/").pop();

    document.querySelectorAll(".nav-link").forEach(function (link) {
        if (link.getAttribute("href") === currentPage) {
            link.classList.add("active");
            link.setAttribute("aria-current", "page");
        }
    });

    document.getElementById("logoutButton")
        .addEventListener("click", logout);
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
