(async function () {
  'use strict';
  const { el, isOld, formatAge, levelInfo, showMessage, LEVELS } = MM.util;

  const TYPE_LABEL = { BLOCKAGE: 'Blocked drain', FLOODING: 'Flooding', STANDING_WATER: 'Standing water' };
  // Same tunable thresholds as the backend: LOW <30, MODERATE <55, HIGH <75, CRITICAL >=75
  const levelOf = s => (s == null ? 'UNKNOWN' : s >= 75 ? 'CRITICAL' : s >= 55 ? 'HIGH' : s >= 30 ? 'MODERATE' : 'LOW');
  const $ = id => document.getElementById(id);
  const state = { locations: [], incidents: [], hotspots: [], handles: {}, watch: {}, counts: {}, fitted: false };
  let map = null;

  // The public map must only show live, non-duplicate reports, even when staff are logged in
  const isPublic = i => i.status !== 'REJECTED' && !i.duplicateOf && i.ageMinutes <= 48 * 60;

  /* ---------- small DOM helpers (all text goes in as text, never as HTML) ---------- */
  function badgeEl(level) {
    const key = LEVELS[level] ? level : 'UNKNOWN';
    return el('span', { class: 'badge level-' + key }, [el('span', { 'aria-hidden': 'true', text: LEVELS[key].icon + ' ' }), LEVELS[key].label]);
  }
  function svgIcon(svg) {                       // svg strings are constants from map.js, not user data
    const s = el('span', { class: 'legend-icon', 'aria-hidden': 'true' });
    s.innerHTML = svg;
    return s;
  }
  const plural = (n, w) => `${n} ${w}${n === 1 ? '' : 's'}`;

  function reportRow(i) {
    const old = isOld(i.ageMinutes), verified = i.status === 'VERIFIED';
    const meta = [formatAge(i.ageMinutes), i.depthCm != null ? `about ${i.depthCm} cm deep` : null].filter(Boolean).join(', ');
    return el('li', { class: 'report-item' + (old ? ' is-old' : '') }, [
      el('div', { class: 'report-head' }, [
        el('strong', { text: TYPE_LABEL[i.type] || i.type }),
        el('span', { class: 'tag ' + (verified ? 'tag-verified' : 'tag-unverified'), text: verified ? '✓ Verified' : 'Unverified' })]),
      el('div', { class: 'report-meta', text: meta }),
      old ? el('div', { class: 'report-old', text: 'Older report, may not be live' }) : null,
      i.description ? el('div', { class: 'report-desc', text: i.description }) : null
    ]);
  }

  function locationPopup(l, reports, watch) {
    const flags = l.flags || [];
    return el('div', { class: 'popup' }, [
      el('h3', { text: l.name }),
      el('p', { class: 'popup-sub', text: l.ward }),
      el('div', { class: 'popup-score' }, [badgeEl(l.riskLevel),
        el('strong', { text: l.riskScore == null ? 'No score' : `${l.riskScore}/100` })]),
      flags.length ? el('ul', { class: 'popup-flags' }, flags.map(f => el('li', { text: f }))) : null,
      watch ? el('p', { class: 'popup-watch', text: 'Watchlist, not currently flooded. No reports in the last 48 hours.' })
            : el('ul', { class: 'reports' }, reports.map(reportRow)),
      el('a', { class: 'popup-link', href: 'explain.html?id=' + encodeURIComponent(l.id), text: 'Why this score' })
    ]);
  }

  /* ---------- data ---------- */
  async function loadData() {
    const [locations, incidents, hotspots] = await Promise.all([
      MM.api.getLocations(),
      MM.api.getIncidents().catch(() => []),
      MM.api.getHotspots().catch(() => [])
    ]);
    Object.assign(state, { locations, incidents: incidents.filter(isPublic), hotspots });
  }

  // Works even if the map failed to load, so the list is always correct
  function computeStats() {
    state.watch = {}; state.counts = {};
    state.locations.forEach(l => {
      const n = state.incidents.filter(i => i.locationId === l.id).length;
      state.counts[l.id] = n;
      state.watch[l.id] = n === 0;
    });
  }

  /* ---------- map ---------- */
  function applyToggles() {
    if (!map) return;
    map.setGroupVisible('reports', $('t-reports').checked);
    map.setGroupVisible('watchlist', $('t-watchlist').checked);
    map.setGroupVisible('hotspots', $('t-hotspots').checked);
  }

  function renderMap() {
    if (!map) return;
    map.clear();
    state.handles = {};
    applyToggles();

    state.locations.forEach(l => {
      const reports = state.incidents.filter(i => i.locationId === l.id);
      const watch = reports.length === 0;
      state.handles[l.id] = map.addMarker({
        group: watch ? 'watchlist' : 'locations', lat: l.lat, lng: l.lng, z: 3,
        title: `${l.name}: ${levelInfo(l.riskLevel).label} risk${watch ? ', watchlist' : ''}`,
        icon: { svg: MM.map.pinSvg(l.riskLevel, watch), w: 34, h: 44, anchorY: 44 },
        popup: locationPopup(l, reports, watch)
      });
    });

    state.incidents.forEach(i => {
      map.addMarker({
        group: 'reports', lat: i.lat, lng: i.lng, z: 1,
        title: `${TYPE_LABEL[i.type] || i.type}, ${formatAge(i.ageMinutes)}, ${i.status === 'VERIFIED' ? 'verified' : 'unverified'}`,
        icon: { svg: MM.map.dotSvg(i.status === 'VERIFIED', isOld(i.ageMinutes)), w: 20, h: 20, anchorY: 10 },
        popup: el('div', { class: 'popup' }, [el('ul', { class: 'reports' }, [reportRow(i)])])
      });
    });

    state.hotspots.forEach(h => {
      const level = levelOf(h.avgRisk);
      map.addCircle({
        group: 'hotspots', lat: h.centerLat, lng: h.centerLng, radius: 300 + (h.incidentCount || 0) * 100,
        color: LEVELS[level].color,
        popup: el('div', { class: 'popup' }, [
          el('h3', { text: 'Hotspot cluster' }),
          el('div', { class: 'popup-score' }, [badgeEl(level), el('strong', { text: h.avgRisk == null ? 'No score' : `avg ${h.avgRisk}/100` })]),
          el('p', { text: plural(h.incidentCount || 0, 'current report') }),
          el('p', { text: 'Suggested action: ' + (h.suggestedAction || 'none') }),
          el('p', { class: 'popup-sub', text: 'Suggestion only. Engineers must validate.' })])
      });
    });

    if (!state.fitted && state.locations.length) {
      map.fitBounds(state.locations.map(l => ({ lat: l.lat, lng: l.lng })));
      state.fitted = true;
    }
  }

  function focusLocation(l) {
    if (!map || !state.handles[l.id]) return;
    if (state.watch[l.id] && !$('t-watchlist').checked) { $('t-watchlist').checked = true; applyToggles(); }
    if (matchMedia('(max-width: 960px)').matches) $('map').scrollIntoView({ block: 'center' });
    state.handles[l.id].open();
  }

  /* ---------- list, summary, legend ---------- */
  function renderList() {
    const sorted = state.locations.slice().sort((a, b) => (b.riskScore ?? -1) - (a.riskScore ?? -1));
    $('loc-list').replaceChildren(...sorted.map(l => {
      const key = LEVELS[l.riskLevel] ? l.riskLevel : 'UNKNOWN';
      const watch = state.watch[l.id], n = state.counts[l.id] || 0, flags = l.flags || [];
      return el('li', { class: `loc-item bar-${key}${watch ? ' is-watch' : ''}` }, el('div', { class: 'loc-body' }, [
        el('div', { class: 'loc-top' }, [
          el('div', {}, [el('h3', { class: 'loc-name', text: l.name }), el('p', { class: 'loc-ward', text: l.ward })]),
          el('div', { class: 'loc-score' }, [l.riskScore == null ? 'n/a' : String(l.riskScore),
                                             el('span', { class: 'loc-score-max', text: l.riskScore == null ? '' : '/100' })])]),
        el('div', { class: 'loc-meta' }, [badgeEl(l.riskLevel),
          el('span', { class: 'loc-status', text: watch ? 'Watchlist, not currently flooded' : plural(n, 'current report') })]),
        flags.length ? el('p', { class: 'loc-flag', text: `⚠ ${plural(flags.length, 'input')} excluded: data missing or stale` }) : null,
        el('div', { class: 'loc-actions' }, [
          map ? el('button', { type: 'button', class: 'link-btn', text: 'Show on map', onclick: () => focusLocation(l) }) : null,
          el('a', { href: 'explain.html?id=' + encodeURIComponent(l.id), text: 'Why this score' })])
      ]));
    }));
  }

  function renderSummary() {
    const locs = state.locations;
    if (!locs.length) { $('summary').textContent = 'No monitored locations yet.'; return; }
    const hi = locs.filter(l => l.riskLevel === 'HIGH' || l.riskLevel === 'CRITICAL').length;
    const newest = Math.min(...locs.map(l => (Date.now() - new Date(l.computedAt).getTime()) / 60000));
    $('summary').textContent =
      (hi ? `${hi} of ${locs.length} monitored locations are at High or Critical risk.` : `None of the ${locs.length} monitored locations is at High or Critical risk.`) +
      ` Newest score computed ${formatAge(newest)}, using simulated rainfall.`;
    $('level-counts').replaceChildren(...['CRITICAL', 'HIGH', 'MODERATE', 'LOW', 'UNKNOWN'].map(k => {
      const n = locs.filter(l => (LEVELS[l.riskLevel] ? l.riskLevel : 'UNKNOWN') === k).length;
      return n || k !== 'UNKNOWN' ? el('span', { class: 'count-chip' }, [badgeEl(k), el('strong', { text: String(n) })]) : null;
    }).filter(Boolean));
  }

  function renderLegend() {
    const item = (svg, text) => el('span', { class: 'legend-item' }, [svgIcon(svg), text]);
    $('legend').replaceChildren(
      el('div', { class: 'legend-group' }, [el('span', { class: 'legend-title', text: 'Risk level' }), ...['LOW', 'MODERATE', 'HIGH', 'CRITICAL'].map(badgeEl)]),
      el('div', { class: 'legend-group' }, [el('span', { class: 'legend-title', text: 'Reports' }),
        item(MM.map.dotSvg(true, false), 'Verified'), item(MM.map.dotSvg(false, false), 'Unverified'),
        item(MM.map.dotSvg(false, true), 'Over 2 h old, may not be live')]),
      el('div', { class: 'legend-group' }, [el('span', { class: 'legend-title', text: 'Pins' }),
        item(MM.map.pinSvg('MODERATE', true), 'Dashed: watchlist, not currently flooded')]));
  }

  /* ---------- refresh + startup ---------- */
  async function refresh() {
    const btn = $('refresh');
    btn.disabled = true;
    try {
      await loadData();
      $('page-message').replaceChildren();
      computeStats(); renderMap(); renderList(); renderSummary();
      $('loaded-at').textContent = 'Loaded ' + new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    } catch (e) {
      showMessage($('page-message'), 'error', `Could not load risk data: ${e.message}`);
    } finally { btn.disabled = false; }
  }

  await MM.ready;
  renderLegend();
  ['t-reports', 't-watchlist', 't-hotspots'].forEach(id => $(id).addEventListener('change', applyToggles));
  $('refresh').addEventListener('click', refresh);

  try {
    map = await MM.map.create($('map'));
    $('map-status').hidden = true;
    if (map.fallbackReason) {
      showMessage($('map-note'), 'info', `Showing OpenStreetMap because ${map.fallbackReason}.`);
    }
  } catch (e) {
    $('map-status').textContent = 'The map could not load. The list still shows every location.';
  }
  await refresh();
})();