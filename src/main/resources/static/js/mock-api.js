(function (global) {
  'use strict';
  const MM = (global.MM = global.MM || {});
  const { ApiError } = MM.util;
  const cfg = global.MM_CONFIG;
  const KEY = 'mm_mock_state_v1';
  const FACTORS = ['P', 'H', 'B', 'D', 'I'];
  const NAMES = { P: 'Rainfall severity', H: 'Historical flooding', B: 'Blockage evidence',
                  D: 'Drainage maintenance', I: 'Critical-access impact' };
  const minsAgo = m => new Date(Date.now() - m * 60000).toISOString();

  /* ---------------- Seed data (fictional "Demo City") ---------------- */
  function seed() {
    return {
      nextIncidentId: 107, nextUserId: 4,
      users: [
        { id: 1, name: 'Asha Citizen',  email: 'citizen@demo.city',  password: 'demo1234', role: 'CITIZEN' },
        { id: 2, name: 'Omar Official', email: 'official@demo.city', password: 'demo1234', role: 'OFFICIAL' },
        { id: 3, name: 'Priya Admin',   email: 'admin@demo.city',    password: 'demo1234', role: 'ADMIN' }
      ],
      config: { weights: { P: 0.30, H: 0.25, B: 0.20, D: 0.15, I: 0.10 },
                duplicateWindowMin: 30, duplicateRadiusM: 150, workOrderThreshold: 75 },
      // inputs: null = missing/stale -> flagged + excluded from the score
      locations: [
        { id: 1, name: 'Riverside Underpass',  ward: 'Ward 4', lat: 12.9716, lng: 77.5946, impactScore: 85,
          inputs: { P: 80, H: 90, B: 70, D: 60, I: 85 }, missing: {}, computedAt: minsAgo(10) },
        { id: 2, name: 'Market Street Junction', ward: 'Ward 2', lat: 12.9780, lng: 77.6010, impactScore: 70,
          inputs: { P: 80, H: 60, B: null, D: 75, I: 70 },
          missing: { B: 'no verified blockage report in the last 24 h' }, computedAt: minsAgo(10) },
        { id: 3, name: 'Central Hospital Road', ward: 'Ward 1', lat: 12.9690, lng: 77.5890, impactScore: 100,
          inputs: { P: 80, H: 40, B: 20, D: 30, I: 100 }, missing: {}, computedAt: minsAgo(10) },
        { id: 4, name: 'Lakeview Colony', ward: 'Ward 6', lat: 12.9850, lng: 77.6100, impactScore: 30,
          inputs: { P: 80, H: 75, B: 40, D: 85, I: 30 }, missing: {}, computedAt: minsAgo(10) },
        { id: 5, name: 'Old Bus Depot', ward: 'Ward 3', lat: 12.9600, lng: 77.6000, impactScore: 40,
          inputs: { P: null, H: 20, B: 10, D: 20, I: 40 },
          missing: { P: 'last rainfall reading is 7 h old (stale)' }, computedAt: minsAgo(10) }
      ],
      incidents: [
        { id: 101, locationId: 1, reporterId: 1, type: 'FLOODING', depthCm: 35, description: 'Water over the kerb, cars turning back.',
          photoFile: 'demo1.jpg', lat: 12.9717, lng: 77.5947, status: 'PENDING', duplicateOf: null, reportedAt: minsAgo(20), verifiedBy: null, verifiedAt: null },
        { id: 102, locationId: 1, reporterId: 1, type: 'BLOCKAGE', depthCm: 10, description: 'Plastic and leaves blocking the culvert inlet.',
          photoFile: null, lat: 12.9715, lng: 77.5944, status: 'VERIFIED', duplicateOf: null, reportedAt: minsAgo(45), verifiedBy: 2, verifiedAt: minsAgo(30) },
        { id: 103, locationId: 2, reporterId: 1, type: 'STANDING_WATER', depthCm: 8, description: 'Puddle has not drained since morning.',
          photoFile: null, lat: 12.9781, lng: 77.6011, status: 'PENDING', duplicateOf: null, reportedAt: minsAgo(185), verifiedBy: null, verifiedAt: null },
        { id: 104, locationId: 4, reporterId: 2, type: 'BLOCKAGE', depthCm: 0, description: 'Drain cover missing, debris inside.',
          photoFile: null, lat: 12.9851, lng: 77.6101, status: 'VERIFIED', duplicateOf: null, reportedAt: minsAgo(26 * 60), verifiedBy: 2, verifiedAt: minsAgo(25 * 60) },
        { id: 105, locationId: 1, reporterId: 1, type: 'FLOODING', depthCm: 30, description: 'Same flooding as above.',
          photoFile: null, lat: 12.9716, lng: 77.5948, status: 'PENDING', duplicateOf: 101, reportedAt: minsAgo(15), verifiedBy: null, verifiedAt: null },
        { id: 106, locationId: 3, reporterId: 1, type: 'STANDING_WATER', depthCm: 2, description: 'Looks like a car-wash leak.',
          photoFile: null, lat: 12.9691, lng: 77.5891, status: 'REJECTED', duplicateOf: null, reportedAt: minsAgo(300), verifiedBy: 2, verifiedAt: minsAgo(280) }
      ],
      workOrders: [
        { id: 1, locationId: 1, locationName: 'Riverside Underpass', title: 'Clear culvert inlet', priority: 92, status: 'OPEN', createdAt: minsAgo(25), completedAt: null, riskBefore: 78, riskAfter: null },
        { id: 2, locationId: 2, locationName: 'Market Street Junction', title: 'Inspect storm-drain grating', priority: 71, status: 'OPEN', createdAt: minsAgo(90), completedAt: null, riskBefore: 68, riskAfter: null },
        { id: 3, locationId: 4, locationName: 'Lakeview Colony', title: 'De-silt drain line', priority: 58, status: 'IN_PROGRESS', createdAt: minsAgo(600), completedAt: null, riskBefore: 62, riskAfter: null },
        { id: 4, locationId: 3, locationName: 'Central Hospital Road', title: 'Clean gully pots', priority: 40, status: 'DONE', createdAt: minsAgo(4000), completedAt: minsAgo(2500), riskBefore: 62, riskAfter: 38 }
      ],
      recommendations: [
        { id: 1, locationId: 1, locationName: 'Riverside Underpass', status: 'PENDING',
          text: 'Pre-position a pump and clear the culvert inlet before the next heavy rain.',
          rationale: 'High historical frequency and verified blockage evidence.' },
        { id: 2, locationId: 2, locationName: 'Market Street Junction', status: 'PENDING',
          text: 'Send an inspection crew to check the drain grating; blockage evidence is missing.',
          rationale: 'Drainage concern is high but no recent verified blockage data.' },
        { id: 3, locationId: 4, locationName: 'Lakeview Colony', status: 'PENDING',
          text: 'Add this drain line to the next de-silting round.',
          rationale: 'Drainage maintenance concern is 85/100.' }
      ]
    };
  }

  function loadState() {
    try { const raw = sessionStorage.getItem(KEY); if (raw) return JSON.parse(raw); } catch (e) { /* ignore */ }
    return seed();
  }
  let state = loadState();
  function save() { try { sessionStorage.setItem(KEY, JSON.stringify(state)); } catch (e) { /* ignore */ } }

  /* ---------------- Helpers ---------------- */
  const round1 = n => Math.round(n * 10) / 10;
  const ageMin = iso => Math.round((Date.now() - new Date(iso).getTime()) / 60000);
  const isStaff = u => !!u && (u.role === 'OFFICIAL' || u.role === 'ADMIN');
  const clone = x => JSON.parse(JSON.stringify(x === undefined ? null : x));
  function currentUser() {
    const id = Number(sessionStorage.getItem('mm_mock_uid'));
    return state.users.find(u => u.id === id) || null;
  }
  const publicUser = u => ({ id: u.id, name: u.name, role: u.role });

  function levelFor(score) {
    if (score == null) return 'UNKNOWN';
    return score >= 75 ? 'CRITICAL' : score >= 55 ? 'HIGH' : score >= 30 ? 'MODERATE' : 'LOW';
  }

  // R = sum(w*v) / sum(w of available inputs). Missing inputs are flagged and excluded.
  function computeRisk(loc) {
    const w = state.config.weights;
    const flags = [], contributions = {};
    let sumW = 0;
    FACTORS.forEach(k => {
      if (loc.inputs[k] == null) {
        flags.push(`${NAMES[k]} (${k}) missing: ${loc.missing[k] || 'no data'}. Excluded; remaining weights re-normalised.`);
        contributions[k] = null;
      } else sumW += w[k];
    });
    if (sumW === 0) return { score: null, level: 'UNKNOWN', contributions, flags };
    let score = 0;
    FACTORS.forEach(k => {
      if (loc.inputs[k] != null) {
        const c = (w[k] / sumW) * loc.inputs[k];
        contributions[k] = round1(c);
        score += c;
      }
    });
    score = round1(score);
    return { score, level: levelFor(score), contributions, flags };
  }

  function incidentView(i, withPrivate) {
    const v = { ...i, ageMinutes: ageMin(i.reportedAt) };
    if (!withPrivate) { delete v.reporterId; delete v.verifiedBy; }
    return v;
  }
  const publiclyVisible = i => i.status !== 'REJECTED' && !i.duplicateOf && ageMin(i.reportedAt) <= 48 * 60;

  function distM(a, b) {
    const R = 6371000, rad = x => x * Math.PI / 180;
    const dLat = rad(b.lat - a.lat), dLng = rad(b.lng - a.lng);
    const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLng / 2) ** 2;
    return 2 * R * Math.asin(Math.sqrt(h));
  }
  const needLoc = id => {
    const l = state.locations.find(x => x.id === Number(id));
    if (!l) throw new ApiError(404, `Location ${id} not found.`);
    return l;
  };

  /* ---------------- Routes ---------------- */
  const routes = [];
  // roles: undefined = public; [] = any logged-in user; ['OFFICIAL','ADMIN'] = those roles
  function route(method, pattern, roles, fn) {
    routes.push({ method, roles, fn, re: new RegExp('^' + pattern.replace(/:(\w+)/g, '(?<$1>[^/]+)') + '$') });
  }

  // --- auth ---
  route('POST', '/auth/register', undefined, ({ body }) => {
    const { name, email, password } = body || {};
    if (!name || !name.trim()) throw new ApiError(400, 'Name is required.');
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email || '')) throw new ApiError(400, 'A valid email is required.');
    if (!password || password.length < 8) throw new ApiError(400, 'Password must be at least 8 characters.');
    if (state.users.some(u => u.email.toLowerCase() === email.toLowerCase())) throw new ApiError(409, 'That email is already registered.');
    const u = { id: state.nextUserId++, name: name.trim(), email, password, role: 'CITIZEN' };
    state.users.push(u);
    return publicUser(u);
  });
  route('POST', '/auth/login', undefined, ({ body }) => {
    const u = state.users.find(x => x.email.toLowerCase() === String((body || {}).email || '').toLowerCase()
                                 && x.password === (body || {}).password);
    if (!u) throw new ApiError(401, 'Incorrect email or password.');
    sessionStorage.setItem('mm_mock_uid', String(u.id));
    return publicUser(u);
  });
  route('POST', '/auth/logout', undefined, () => { sessionStorage.removeItem('mm_mock_uid'); return null; });
  route('GET', '/auth/me', undefined, () => {
    const u = currentUser();
    if (!u) throw new ApiError(401, 'Not logged in.');
    return publicUser(u);
  });

  // --- locations ---
  route('GET', '/locations', undefined, () => state.locations.map(l => {
    const r = computeRisk(l);
    return { id: l.id, name: l.name, ward: l.ward, lat: l.lat, lng: l.lng, impactScore: l.impactScore,
             riskScore: r.score, riskLevel: r.level, flags: r.flags, computedAt: l.computedAt };
  }));
  route('GET', '/locations/:id/explanation', undefined, ({ params }) => {
    const l = needLoc(params.id), r = computeRisk(l);
    const recent = state.incidents.filter(i => i.locationId === l.id && publiclyVisible(i)).map(i => incidentView(i, false));
    return { score: r.score, level: r.level, contributions: r.contributions, flags: r.flags, recentIncidents: recent };
  });

  // --- incidents ---
  route('POST', '/incidents', [], ({ formData, user }) => {
    const f = k => formData.get(k);
    const loc = needLoc(f('locationId'));
    const type = f('type');
    if (!['BLOCKAGE', 'FLOODING', 'STANDING_WATER'].includes(type)) throw new ApiError(400, 'Invalid report type.');
    const depth = f('depthCm') === '' || f('depthCm') == null ? null : Number(f('depthCm'));
    if (depth != null && (isNaN(depth) || depth < 0 || depth > 300)) throw new ApiError(400, 'Depth must be between 0 and 300 cm.');
    const description = String(f('description') || '').slice(0, 500);
    const photo = f('photo');
    const hasPhoto = photo && photo.size > 0;
    if (hasPhoto && !['image/jpeg', 'image/png'].includes(photo.type)) throw new ApiError(400, 'Photo must be JPG or PNG.');
    if (hasPhoto && photo.size > 3 * 1024 * 1024) throw new ApiError(400, 'Photo must be 3 MB or smaller.');
    const lat = f('lat') ? Number(f('lat')) : loc.lat, lng = f('lng') ? Number(f('lng')) : loc.lng;

    const cutoff = state.config.duplicateWindowMin;
    const dup = state.incidents.filter(i => i.locationId === loc.id && i.type === type && !i.duplicateOf
        && i.status !== 'REJECTED' && ageMin(i.reportedAt) <= cutoff
        && distM({ lat, lng }, { lat: i.lat, lng: i.lng }) <= state.config.duplicateRadiusM)
      .sort((a, b) => new Date(a.reportedAt) - new Date(b.reportedAt))[0];

    const inc = { id: state.nextIncidentId++, locationId: loc.id, reporterId: user.id, type, depthCm: depth,
      description, photoFile: hasPhoto ? photo.name : null, lat, lng, status: 'PENDING',
      duplicateOf: dup ? dup.id : null, reportedAt: new Date().toISOString(), verifiedBy: null, verifiedAt: null };
    state.incidents.push(inc);
    const res = { id: inc.id, status: inc.status, duplicateOf: inc.duplicateOf };
    if (hasPhoto) res.imageHint = 'Automated hint (illustrative): the photo may show standing water. A human still verifies it.';
    return res;
  });

  route('GET', '/incidents', undefined, ({ query, user }) => {
    const staff = isStaff(user);
    let list = state.incidents.slice();
    if (query.mine === 'true') {
      if (!user) throw new ApiError(401, 'Please log in.');
      list = list.filter(i => i.reporterId === user.id);
    } else if (!staff) {
      if (query.status === 'PENDING') throw new ApiError(403, 'Only officials can list pending reports.');
      list = list.filter(publiclyVisible);
    }
    if (query.status) list = list.filter(i => i.status === query.status);
    if (query.locationId) list = list.filter(i => i.locationId === Number(query.locationId));
    list.sort((a, b) => new Date(b.reportedAt) - new Date(a.reportedAt));
    return list.map(i => incidentView(i, staff || query.mine === 'true'));
  });

  function decide(status) {
    return ({ params, user }) => {
      const inc = state.incidents.find(i => i.id === Number(params.id));
      if (!inc) throw new ApiError(404, `Report ${params.id} not found.`);
      if (inc.status !== 'PENDING') throw new ApiError(409, `Report is already ${inc.status}.`);
      inc.status = status; inc.verifiedBy = user.id; inc.verifiedAt = new Date().toISOString();
      const loc = needLoc(inc.locationId);
      if (status === 'VERIFIED') {                       // verification recomputes this location's risk
        loc.inputs.B = Math.min(100, (loc.inputs.B ?? 30) + 15);
        delete loc.missing.B;
      }
      loc.computedAt = new Date().toISOString();
      return incidentView(inc, true);
    };
  }
  route('POST', '/incidents/:id/verify', ['OFFICIAL', 'ADMIN'], decide('VERIFIED'));
  route('POST', '/incidents/:id/reject', ['OFFICIAL', 'ADMIN'], decide('REJECTED'));

  // --- work orders ---
  route('GET', '/workorders', ['OFFICIAL', 'ADMIN'], () => state.workOrders.slice().sort((a, b) => b.priority - a.priority));
  route('PATCH', '/workorders/:id/status', ['OFFICIAL', 'ADMIN'], ({ params, body }) => {
    const wo = state.workOrders.find(w => w.id === Number(params.id));
    if (!wo) throw new ApiError(404, 'Work order not found.');
    if (!['IN_PROGRESS', 'DONE'].includes((body || {}).status)) throw new ApiError(400, 'Status must be IN_PROGRESS or DONE.');
    wo.status = body.status;
    if (wo.status === 'DONE') wo.completedAt = new Date().toISOString(); // riskAfter stays null until re-assessed
    return wo;
  });

  // --- recommendations ---
  route('GET', '/recommendations', ['OFFICIAL', 'ADMIN'], () => state.recommendations);
  route('PATCH', '/recommendations/:id', ['OFFICIAL', 'ADMIN'], ({ params, body }) => {
    const r = state.recommendations.find(x => x.id === Number(params.id));
    if (!r) throw new ApiError(404, 'Recommendation not found.');
    if (!['ACCEPTED', 'DISMISSED'].includes((body || {}).status)) throw new ApiError(400, 'Status must be ACCEPTED or DISMISSED.');
    r.status = body.status;
    return r;
  });

  // --- hotspots (fake clusters built from existing locations) ---
  route('GET', '/hotspots', undefined, () => [[1, 3], [2, 4]].map((ids, n) => {
    const locs = ids.map(needLoc), risks = locs.map(l => computeRisk(l).score).filter(s => s != null);
    const avg = risks.length ? round1(risks.reduce((a, b) => a + b, 0) / risks.length) : null;
    const count = state.incidents.filter(i => ids.includes(i.locationId) && publiclyVisible(i)).length;
    return { clusterId: n + 1,
      centerLat: round1(locs.reduce((a, l) => a + l.lat, 0) / locs.length * 1e4) / 1e4 || locs[0].lat,
      centerLng: locs.reduce((a, l) => a + l.lng, 0) / locs.length,
      incidentCount: count, locationIds: ids, avgRisk: avg,
      suggestedAction: avg >= 75 ? 'Dispatch an inspection crew; consider pre-positioning pumps.'
                     : avg >= 55 ? 'Schedule a priority drain inspection.' : 'Monitor; no action suggested yet.' };
  }));

  // --- config ---
  route('GET', '/config', ['ADMIN'], () => state.config);
  route('PUT', '/config', ['ADMIN'], ({ body }) => {
    const w = (body || {}).weights || {};
    if (!FACTORS.every(k => typeof w[k] === 'number' && w[k] >= 0 && w[k] <= 1)) throw new ApiError(400, 'Each weight must be a number from 0 to 1.');
    const sum = FACTORS.reduce((a, k) => a + w[k], 0);
    if (Math.abs(sum - 1) > 0.001) throw new ApiError(400, `Weights must add up to 1 (currently ${round1(sum * 100) / 100}).`);
    ['duplicateWindowMin', 'duplicateRadiusM', 'workOrderThreshold'].forEach(k => {
      if (typeof body[k] !== 'number' || body[k] < 0) throw new ApiError(400, `${k} must be a non-negative number.`);
    });
    state.config = { weights: w, duplicateWindowMin: body.duplicateWindowMin,
                     duplicateRadiusM: body.duplicateRadiusM, workOrderThreshold: body.workOrderThreshold };
    state.locations.forEach(l => { l.computedAt = new Date().toISOString(); });
    return state.config;
  });

  /* ---------------- Entry point used by api.js ---------------- */
  async function handle(method, path, opts) {
    opts = opts || {};
    await new Promise(r => setTimeout(r, cfg.MOCK_DELAY_MS || 0));
    for (const r of routes) {
      if (r.method !== method) continue;
      const m = r.re.exec(path);
      if (!m) continue;
      const user = currentUser();
      if (r.roles) {
        if (!user) throw new ApiError(401, 'Please log in.');
        if (r.roles.length && !r.roles.includes(user.role)) throw new ApiError(403, 'You do not have permission to do that.');
      }
      const out = await r.fn({ params: m.groups || {}, query: opts.query || {}, body: opts.body,
                               formData: opts.formData, user });
      save();
      return clone(out);
    }
    throw new ApiError(404, `No mock route for ${method} ${path}`);
  }

  MM.mock = { handle, reset() { sessionStorage.removeItem(KEY); sessionStorage.removeItem('mm_mock_uid'); state = seed(); } };
})(window);