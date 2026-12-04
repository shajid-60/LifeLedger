// Talks to the LifeLedger REST API (/api/v1) and keeps the login session.

const SESSION_KEY = 'lifeledger.session';

/** The logged-in user: { token, expiresAt, user: { id, name, email, roles } } or null. */
export const session = {
  get() {
    try {
      const s = JSON.parse(localStorage.getItem(SESSION_KEY));
      if (!s || !s.token) return null;
      if (s.expiresAt && Date.parse(s.expiresAt) <= Date.now()) {
        localStorage.removeItem(SESSION_KEY);
        return null;
      }
      return s;
    } catch {
      return null;
    }
  },
  set(login) {
    localStorage.setItem(SESSION_KEY, JSON.stringify({
      token: login.accessToken, expiresAt: login.expiresAt, user: login.user,
    }));
  },
  updateUser(user) {
    const s = this.get();
    if (s) localStorage.setItem(SESSION_KEY, JSON.stringify({ ...s, user }));
  },
  clear() {
    localStorage.removeItem(SESSION_KEY);
  },
  user() {
    return this.get()?.user ?? null;
  },
  hasRole(role) {
    return (this.user()?.roles ?? []).includes(role);
  },
};

/** A failed request, carrying the server's ProblemDetail (title, detail, errors per field). */
export class ApiError extends Error {
  constructor(status, problem) {
    super(problem?.detail || problem?.title || `Request failed (${status})`);
    this.status = status;
    this.problem = problem || {};
    this.fieldErrors = problem?.errors || {};
  }
}

/** Builds "?a=1&b=2", skipping empty values. */
export function qs(params = {}) {
  const p = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== '') p.append(k, v);
  }
  const s = p.toString();
  return s ? `?${s}` : '';
}

/**
 * Calls the API. Returns parsed JSON, null for 204, or the Response when asBlob is set.
 * Throws ApiError for any non-2xx answer. A 401 with a stored session ends the session.
 */
export async function api(method, path, body, { asBlob = false } = {}) {
  const headers = { Accept: asBlob ? '*/*' : 'application/json' };
  const s = session.get();
  if (s) headers.Authorization = `Bearer ${s.token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';

  let res;
  try {
    res = await fetch(`/api/v1${path}`, {
      method, headers, body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError(0, { detail: 'Could not reach the server. Check your connection and try again.' });
  }

  if (res.status === 401 && s) {
    session.clear();
    window.dispatchEvent(new CustomEvent('lifeledger:session-ended'));
  }
  if (!res.ok) {
    let problem = {};
    try { problem = await res.json(); } catch { /* not JSON */ }
    throw new ApiError(res.status, problem);
  }
  if (asBlob) return res.blob();
  if (res.status === 204) return null;
  const type = res.headers.get('Content-Type') || '';
  return type.includes('json') ? res.json() : res.text();
}

export const get = (path) => api('GET', path);
export const post = (path, body) => api('POST', path, body ?? undefined);
export const put = (path, body) => api('PUT', path, body);
export const patch = (path, body) => api('PATCH', path, body);
export const del = (path, body) => api('DELETE', path, body);

/** Spring Page JSON or a plain array → { items, page, totalPages, totalElements }. */
export function pageOf(data) {
  if (Array.isArray(data)) return { items: data, page: 0, totalPages: 1, totalElements: data.length };
  const page = data?.page ?? data ?? {};
  return {
    items: data?.content ?? [],
    page: page.number ?? data?.number ?? 0,
    totalPages: page.totalPages ?? data?.totalPages ?? 1,
    totalElements: page.totalElements ?? data?.totalElements ?? (data?.content?.length ?? 0),
  };
}

export async function login(email, password) {
  const result = await post('/auth/login', { email, password });
  session.set(result);
  return result.user;
}

export async function logout() {
  try { await post('/auth/logout'); } catch { /* token may already be invalid */ }
  session.clear();
}

/** Re-reads the profile so role changes (e.g. a shop approval) show without logging in again. */
export async function refreshUser() {
  if (!session.get()) return null;
  try {
    const me = await get('/auth/me');
    session.updateUser(me);
    return me;
  } catch {
    return session.user();
  }
}
