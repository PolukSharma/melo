document.addEventListener("DOMContentLoaded", function () {
    const navigation = document.getElementById("navigation");

    if (!navigation) {
        return;
    }

    navigation.innerHTML = `
        <nav class="navbar" aria-label="Main navigation">
            <a class="logo" href="ranking.html">melo.</a>

            <div class="nav-links">
                <a class="nav-link" href="ranking.html">Ranking</a>
                <a class="nav-link" href="friends.html">Friends</a>
                <a class="nav-link" href="explore.html">Explore</a>
                <a class="nav-link" href="playlist.html">Playlist</a>
                <a class="nav-link" href="profile.html">Profile</a>

                <button class="logout-button" id="logoutButton">
                    Log out
                </button>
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
    try {
        const response = await fetch("api/auth/logout", {
            method: "POST",
            credentials: "same-origin"
        });

        if (!response.ok && response.status !== 401) {
            throw new Error("Logout failed.");
        }

        window.location.replace("login.html");
    } catch (error) {
        alert("Unable to log out. Please try again.");
    }
}