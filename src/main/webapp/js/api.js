// Shared with other Melo pages. All requests stay in this application's context.
const root = new URL('../', import.meta.url);
let csrfToken = null;
export const appUrl = (path) => new URL(path.replace(/^\//, ''), root).href;
export class ApiError extends Error {
  constructor(status, error = {}) {
    super(error.message || 'Something went wrong. Please try again.');
    this.status = status; this.code = error.code; this.field = error.field;
  }
}
export async function request(path, {method = 'GET', body, redirectOn401 = true} = {}) {
  const headers = {Accept: 'application/json'};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (path.replace(/^\//, '').startsWith('api/auth/') && !['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    if (!csrfToken) await session();
    headers['X-CSRF-Token'] = csrfToken;
  }
  let response;
  try {
    response = await fetch(appUrl(path), {method, headers, credentials: 'same-origin', cache: 'no-store',
      ...(body === undefined ? {} : {body: JSON.stringify(body)})});
  } catch {
    throw new Error('Cannot connect to Melo. Check your connection and try again.');
  }
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    if (response.status === 401 && redirectOn401) {
      document.body.hidden = true;
      window.location.replace(appUrl('login.html?expired=1'));
    }
    throw new ApiError(response.status, payload.error);
  }
  const data = payload.data;
  if (data?.csrfToken) csrfToken = data.csrfToken;
  return data;
}
export const session = () => request('api/auth/session', {redirectOn401: false});
export const me = () => request('api/auth/me');
export async function logout() {
  const data = await request('api/auth/logout', {method: 'POST'});
  csrfToken = null;
  window.location.replace(data.redirectUrl);
}
