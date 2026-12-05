import {me} from './api.js';

// Keep account content hidden while revalidating a page restored from browser history.
const content = document.querySelector('#account-content');
const message = document.querySelector('#page-message');
const retry = document.querySelector('#retry-session');
async function checkSession() {
  content.hidden = true; retry.hidden = true; message.hidden = true;
  try {
    const {user} = await me();
    document.querySelector('#username').textContent = user.username;
    content.hidden = false;
  } catch (error) {
    if (error.status !== 401) {
      message.textContent = error.message; message.hidden = false; retry.hidden = false;
    }
  }
}
window.addEventListener('pagehide', () => { content.hidden = true; });
window.addEventListener('pageshow', checkSession);
retry.addEventListener('click', checkSession);
