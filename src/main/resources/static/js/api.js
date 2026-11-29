(function (global) {
  'use strict';
  const MM = (global.MM = global.MM || {});
  const cfg = global.MM_CONFIG;
  const { ApiError } = MM.util;

  const PLACEHOLDER_PHOTO = 'data:image/svg+xml;utf8,' + encodeURIComponent(
    '<svg xmlns="http://www.w3.org/2000/svg" width="320" height="200"><rect width="100%" height="100%" fill="#cbd5e1"/>' +
    '<text x="50%" y="50%" text-anchor="middle" font-family="sans-serif" font-size="16" fill="#334155">Mock photo</text></svg>');

  function buildQuery(q) {
    const p = new URLSearchParams();
    Object.entries(q || {}).forEach(([k, v]) => { if (v !== '' && v != null) p.append(k, v); });
    const s = p.toString();
    return s ? '?' + s : '';
  }
  function cookie(name) {
    const m = document.cookie.match(new RegExp('(?:^|; )' + name + '=([^;]*)'));
    return m ? decodeURIComponent(m[1]) : null;
  }
  function redirectToLogin() {
    const page = (location.pathname.split('/').pop() || 'index.html') + location.search;
    location.replace('login.html?next=' + encodeURIComponent(page));
  }

  async function realRequest(method, path, opts) {
    const init = { method, credentials: 'include', headers: { Accept: 'application/json' } };
    if (opts.formData) init.body = opts.formData;                    // browser sets multipart boundary
    else if (opts.body !== undefined) { init.headers['Content-Type'] = 'application/json'; init.body = JSON.stringify(opts.body); }
    const xsrf = cookie('XSRF-TOKEN');                                // only used if backend enables CSRF cookie
    if (xsrf && method !== 'GET') init.headers['X-XSRF-TOKEN'] = xsrf;

    let res;
    try { res = await fetch(cfg.API_BASE + path + buildQuery(opts.query), init); }
    catch (e) { throw new ApiError(0, 'Cannot reach the server. Check your connection and try again.'); }

    const text = await res.text();
    let data = null;
    if (text) { try { data = JSON.parse(text); } catch (e) { data = null; } }
    if (!res.ok) throw new ApiError(res.status, (data && data.message) || res.statusText || 'Request failed',
                                    data && data.error, data && data.timestamp);
    return data;
  }

  // noRedirect:true = a 401 is an expected answer (login, /auth/me), so don't bounce to login.
  async function request(method, path, opts) {
    opts = opts || {};
    try {
      return cfg.USE_MOCK ? await MM.mock.handle(method, path, opts) : await realRequest(method, path, opts);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401 && !opts.noRedirect) redirectToLogin();
      throw err;
    }
  }

  MM.api = {
    request,
    // auth
    async getMe() {
      try { return await request('GET', '/auth/me', { noRedirect: true }); }
      catch (e) { if (e.status === 401) return null; throw e; }
    },
    login: (email, password) => request('POST', '/auth/login', { body: { email, password }, noRedirect: true }),
    register: (name, email, password) => request('POST', '/auth/register', { body: { name, email, password }, noRedirect: true }),
    logout: () => request('POST', '/auth/logout', { noRedirect: true }),
    // locations / risk
    getLocations: () => request('GET', '/locations'),
    getExplanation: id => request('GET', `/locations/${encodeURIComponent(id)}/explanation`),
    getHotspots: () => request('GET', '/hotspots'),
    // incidents
    createIncident: formData => request('POST', '/incidents', { formData }),
    getIncidents: query => request('GET', '/incidents', { query }),
    getMyIncidents: () => request('GET', '/incidents', { query: { mine: 'true' } }),   // contract change #2
    verifyIncident: id => request('POST', `/incidents/${encodeURIComponent(id)}/verify`),
    rejectIncident: id => request('POST', `/incidents/${encodeURIComponent(id)}/reject`),
    photoUrl: id => cfg.USE_MOCK ? PLACEHOLDER_PHOTO : `${cfg.API_BASE}/incidents/${encodeURIComponent(id)}/photo`, // contract change #1
    // work orders / recommendations
    getWorkOrders: () => request('GET', '/workorders'),
    setWorkOrderStatus: (id, status) => request('PATCH', `/workorders/${encodeURIComponent(id)}/status`, { body: { status } }),
    getRecommendations: () => request('GET', '/recommendations'),
    setRecommendationStatus: (id, status) => request('PATCH', `/recommendations/${encodeURIComponent(id)}`, { body: { status } }),
    // admin config
    getConfig: () => request('GET', '/config'),
    putConfig: cfgBody => request('PUT', '/config', { body: cfgBody })
  };
})(window);