Member 4: Ranking Interface and Personalized Playlist

Owner: Surpreet Kaur (Member 4)

Overview

Responsible for the ranking interface, pairwise comparison interface, personal ranking lists, personalized playlist, and shared application styling and navigation.

Files

File	Purpose
ranking.html	Music search, ranking, and comparison interface
playlist.html	Personalized Top 50 playlist
css/shared.css	Shared application styling and responsive layout
css/ranking.css	Ranking and comparison interface styling
css/playlist.css	Playlist styling
js/navigation.js	Shared navigation, active page indication, and logout
js/ranking.js	Ranking display, search, filtering, reordering, and removal
js/comparison.js	Tier selection and pairwise comparison interface
js/playlist.js	Personalized playlist rendering
PlaylistService.java	Selection of the first 50 ranked songs

Implemented Features

* Separate song and album ranking lists.
* Liked, Okay, and Disliked preference tiers.
* Interactive pairwise comparisons.
* Tie, skip, and cancel options.
* Drag-and-drop reordering and directional controls.
* Re-ranking existing items.
* Removal with confirmation.
* Personalized Top 50 song playlist.
* Empty playlist state.
* Responsive styling and shared navigation.
* Keyboard-accessible interface controls.
* Success and error feedback.

Integration

The initial implementation used sample music and browser local storage to allow independent frontend development and testing.

The integrated implementation on main connects the ranking interface to the team’s authenticated backend. Ranking persistence, comparison decisions, scores, and playlist retrieval are handled by the server.

Item Page Handoff

The ranking page supports:

ranking.html?add=ITEM_ID

On page load, the interface validates the item ID, retrieves the item through api/item?itemId=ITEM_ID, checks whether the item is already ranked, and initiates the ranking flow.

API Endpoints

Method	Endpoint	Purpose
GET	api/search	Search for music
GET	api/item	Retrieve item details
GET	api/ranking	Retrieve personal rankings
POST	api/ranking/start	Start a ranking session
POST	api/ranking/answer	Submit a comparison
POST	api/ranking/skip	Skip a comparison
POST	api/ranking/cancel	Cancel a ranking session
POST	api/ranking/move	Reorder an item
POST	api/ranking/remove	Remove an item
GET	api/playlist	Retrieve the personalized playlist

Testing

Test	Status
JavaScript syntax validation	Passed
Java 17-compatible compilation of initial PlaylistService	Passed
Sample music search	Passed
Ranking and comparison interface	Tested locally
Skip functionality	Passed locally
Drag-and-drop reordering	Passed locally
Removal confirmation	Passed locally
Re-ranking	Passed locally
Song and album filtering	Passed locally
Prototype ranking persistence	Passed locally
Playlist display and updates	Passed locally
PlaylistService 50-song limit	Passed
PlaylistService ordering	Passed
PlaylistService empty input	Passed
Integrated item page handoff	Code verified
Integrated database persistence	Pending end-to-end verification

Assigned design document test cases: TC-17, TC-19, TC-29 through TC-32, TC-45, and TC-46.

Version Control

Original development branch: surpreet-ranking-playlist

Original implementation commit: 213d278

Commit message: Implement ranking interface and personalized playlist

Remaining Verification

The shared styling, navigation, ranking interface, and item page handoff are present on main. Full end-to-end testing with Tomcat, MySQL, authentication, and the integrated ranking backend remains necessary.