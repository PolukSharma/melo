import {request, session} from './api.js';

const form = document.querySelector('#auth-form');
const submit = form.querySelector('[type="submit"]');
const message = document.querySelector('#form-message');
const isRegister = form.dataset.mode === 'register';
const normalLabel = isRegister ? 'Create account' : 'Log in';
function showError(error) {
  message.textContent = error.message; message.hidden = false; message.className = 'message error';
  if (error.field && form.elements.namedItem(error.field)) {
    const input = form.elements.namedItem(error.field);
    input.setAttribute('aria-invalid', 'true'); input.focus();
  } else { message.focus(); }
}
function clearErrors() {
  message.hidden = true; message.textContent = '';
  form.querySelectorAll('[aria-invalid]').forEach(input => input.removeAttribute('aria-invalid'));
}
document.querySelectorAll('[data-toggle-password]').forEach(button => {
  button.addEventListener('click', () => {
    const input = document.getElementById(button.dataset.togglePassword);
    const visible = input.type === 'password'; input.type = visible ? 'text' : 'password';
    button.textContent = visible ? 'Hide' : 'Show'; button.setAttribute('aria-pressed', String(visible));
  });
});
if (new URLSearchParams(window.location.search).has('expired')) {
  message.textContent = 'Your session ended. Log in to continue.';
  message.className = 'message'; message.hidden = false;
}
// Fetch the server's CSRF token before a login or registration submission.
try {
  const current = await session();
  if (current.authenticated) window.location.replace(current.redirectUrl);
} catch (error) { showError(error); }
finally { submit.disabled = false; }

form.addEventListener('submit', async event => {
  event.preventDefault(); clearErrors();
  if (!form.reportValidity()) return;
  const fields = Object.fromEntries(new FormData(form));
  if (isRegister && fields.password !== fields.confirmPassword) {
    showError({message: 'Passwords do not match.', field: 'confirmPassword'}); return;
  }
  submit.disabled = true; submit.textContent = isRegister ? 'Creating account…' : 'Logging in…';
  try {
    const data = await request(`api/auth/${isRegister ? 'register' : 'login'}`, {
      method: 'POST', body: fields, redirectOn401: false
    });
    form.reset(); window.location.replace(data.redirectUrl);
  } catch (error) {
    if (error.code === 'CSRF_INVALID') {
      await session().catch(() => {}); // Refresh token; let the user explicitly submit again.
    }
    showError(error);
  } finally { submit.disabled = false; submit.textContent = normalLabel; }
});
