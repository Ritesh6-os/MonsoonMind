(async function () {
  'use strict';
  const { el, showMessage } = MM.util;
  const $ = id => document.getElementById(id);

  const MAX_BYTES = 3 * 1024 * 1024;
  const FAR_METERS = 2000;
  let map = null;
  let locations = [];
  let picked = null;        // {lat, lng} of the pin
  let previewUrl = null;

  const user = await MM.requireRole();          // must be logged in
  if (!user) return;

  /* ---------- distance helpers ---------- */
  function distanceM(lat1, lng1, lat2, lng2) {
    const R = 6371000, rad = x => x * Math.PI / 180;
    const dLat = rad(lat2 - lat1), dLng = rad(lng2 - lng1);
    const a = Math.sin(dLat / 2) ** 2 + Math.cos(rad(lat1)) * Math.cos(rad(lat2)) * Math.sin(dLng / 2) ** 2;
    return 2 * R * Math.asin(Math.sqrt(a));
  }
  function nearest(lat, lng) {
    let best = null;
    locations.forEach(l => {
      const d = distanceM(lat, lng, l.lat, l.lng);
      if (!best || d < best.dist) best = { loc: l, dist: d };
    });
    return best;
  }
  const fmtDist = m => (m < 1000 ? Math.round(m) + ' m' : (m / 1000).toFixed(1) + ' km');

  /* ---------- the pin ---------- */
  function updateInfo() {
    const box = $('pick-info');
    if (!picked) {
      box.textContent = 'No spot picked yet. Click the map, use the GPS button, or choose a location from the list.';
      return;
    }
    const n = nearest(picked.lat, picked.lng);
    let text = 'Pin at ' + picked.lat.toFixed(5) + ', ' + picked.lng.toFixed(5) + '.';
    if (n) text += ' Nearest monitored location: ' + n.loc.name + ' (' + fmtDist(n.dist) + ' away).';
    if (n && n.dist > FAR_METERS) {
      text += ' This spot is far from every monitored location. Your report will be filed under the nearest one, and officials will see your exact pin.';
    }
    box.textContent = text;
  }

  // The citizen clicked or dragged the pin
  function onPick(p) {
    picked = p;
    const n = nearest(p.lat, p.lng);
    if (n) $('location').value = String(n.loc.id);
    updateInfo();
  }

  // The citizen chose a location from the list (or pressed "Report here" in a popup)
  function selectLocation(loc) {
    $('location').value = String(loc.id);
    picked = { lat: loc.lat, lng: loc.lng };
    if (map) {
      map.setPicker(loc.lat, loc.lng, false);
      map.panTo(loc.lat, loc.lng, 15);
    }
    updateInfo();
  }

  /* ---------- form helpers ---------- */
  function fail(input, message) {
    showMessage($('form-message'), 'error', message);
    input.setAttribute('aria-invalid', 'true');
    input.focus();
  }
  function clearPreview() {
    if (previewUrl) { URL.revokeObjectURL(previewUrl); previewUrl = null; }
    $('preview').replaceChildren();
  }
  function photoError(message) {
    $('photo').value = '';
    clearPreview();
    const box = $('photo-error');
    box.textContent = message;
    box.hidden = false;
  }

  $('description').addEventListener('input', () => {
    $('counter').textContent = $('description').value.length + ' / 500';
  });

  $('photo').addEventListener('change', () => {
    $('photo-error').hidden = true;
    clearPreview();
    const f = $('photo').files[0];
    if (!f) return;
    if (!['image/jpeg', 'image/png'].includes(f.type)) return photoError('The photo must be a JPG or PNG.');
    if (f.size > MAX_BYTES) return photoError('The photo must be 3 MB or smaller.');
    previewUrl = URL.createObjectURL(f);
    $('preview').replaceChildren(
      el('img', { src: previewUrl, alt: 'Preview of the photo you selected' }),
      el('p', { class: 'muted', text: f.name + ' (' + (f.size / 1024 / 1024).toFixed(2) + ' MB)' }));
  });

  $('location').addEventListener('change', () => {
    const loc = locations.find(l => String(l.id) === $('location').value);
    if (loc) selectLocation(loc);
  });

  $('gps').addEventListener('click', () => {
    if (!navigator.geolocation) return showMessage($('form-message'), 'error', 'Your browser does not support GPS.');
    const btn = $('gps');
    btn.disabled = true;
    btn.textContent = 'Finding you...';
    navigator.geolocation.getCurrentPosition(pos => {
      const p = { lat: pos.coords.latitude, lng: pos.coords.longitude };
      if (map) { map.setPicker(p.lat, p.lng, false); map.panTo(p.lat, p.lng, 16); }
      onPick(p);
      btn.disabled = false;
      btn.textContent = 'Use my GPS location';
    }, err => {
      showMessage($('form-message'), 'error',
        err.code === 1 ? 'Location permission was denied. Click the map instead.' : 'Could not get your location. Click the map instead.');
      btn.disabled = false;
      btn.textContent = 'Use my GPS location';
    }, { enableHighAccuracy: true, timeout: 10000 });
  });

  /* ---------- submit ---------- */
  function showResult(res) {
    const box = el('div', { class: 'result-box', tabindex: '-1' });
    box.append(el('h3', { text: 'Report #' + res.id + ' received' }));
    box.append(el('p', { text: 'Status: pending. An official will check it.' }));
    if (res.duplicateOf) {
      box.append(el('p', { text: 'This looks like the same problem as report #' + res.duplicateOf +
        ', so it has been grouped with it. Officials will see both.' }));
    }
    if (res.imageHint) {
      box.append(el('p', { class: 'hint-text', text: res.imageHint }));
    }
    const actions = el('div', { class: 'btn-row' });
    if (!MM_CONFIG.USE_MOCK) {
      actions.append(el('a', { class: 'btn btn-primary', href: MM_CONFIG.API_BASE + '/incidents/' + encodeURIComponent(res.id) + '/pdf',
                               text: 'Download complaint as PDF' }));
    }
    actions.append(el('a', { class: 'btn', href: 'my-reports.html', text: 'View my reports' }));
    box.append(actions);
    box.append(el('div', { class: 'ai-panel' }));      // the AI assessment appears here
    $('result').replaceChildren(box);
    box.focus();
  }

  $('report-form').addEventListener('submit', async e => {
    e.preventDefault();
    $('form-message').replaceChildren();
    $('result').replaceChildren();
    [$('location'), $('depth')].forEach(i => i.removeAttribute('aria-invalid'));

    const loc = $('location').value;
    if (!loc) return fail($('location'), 'Please click the map or choose a location.');
    const depthRaw = $('depth').value.trim();
    if (depthRaw !== '' && (isNaN(Number(depthRaw)) || Number(depthRaw) < 0 || Number(depthRaw) > 300)) {
      return fail($('depth'), 'Depth must be between 0 and 300 cm.');
    }

    const fd = new FormData();
    fd.append('locationId', loc);
    fd.append('type', $('type').value);
    if (depthRaw !== '') fd.append('depthCm', String(Math.round(Number(depthRaw))));
    const desc = $('description').value.trim();
    if (desc) fd.append('description', desc);
    if (picked) { fd.append('lat', String(picked.lat)); fd.append('lng', String(picked.lng)); }
    const photo = $('photo').files[0];
    if (photo) fd.append('photo', photo);

    const btn = $('submit');
    btn.disabled = true;
    btn.textContent = photo ? 'Sending (photo analysis can take a few seconds)...' : 'Sending...';
    try {
      const res = await MM.api.createIncident(fd);
      showResult(res);
      // Ask the backend for the AI assessment (depth estimate, provisional score, situation report)
      const aiBox = $('result').querySelector('.ai-panel');
      if (aiBox && !MM_CONFIG.USE_MOCK) MM.aiPanel.load(res.id, aiBox);
      $('description').value = '';
      $('counter').textContent = '0 / 500';
      $('depth').value = '';
      $('photo').value = '';
      clearPreview();
    } catch (err) {
      showMessage($('form-message'), 'error', err.message);
    } finally {
      btn.disabled = false;
      btn.textContent = 'Submit report';
    }
  });

  /* ---------- start ---------- */
  try {
    locations = await MM.api.getLocations();
  } catch (err) {
    showMessage($('page-message'), 'error', 'Could not load the locations: ' + err.message);
    return;
  }
  locations.forEach(l => $('location').append(el('option', { value: String(l.id), text: l.name + ' (' + l.ward + ')' })));

  try {
    map = await MM.map.create($('picker-map'));
    if (map.fallbackReason) {
      showMessage($('map-note'), 'info', 'Showing OpenStreetMap because ' + map.fallbackReason + '.');
    }
    locations.forEach(l => {
      map.addMarker({
        lat: l.lat, lng: l.lng, group: 'locations', z: 3,
        title: l.name + ' (monitored location)',
        icon: { svg: MM.map.pinSvg(l.riskLevel, false), w: 34, h: 44, anchorY: 44 },
        popup: el('div', { class: 'popup' }, [
          el('h3', { text: l.name }),
          el('p', { class: 'popup-sub', text: l.ward }),
          el('button', { type: 'button', class: 'btn btn-small', text: 'Report here', onclick: () => selectLocation(l) })])
      });
    });
    map.fitBounds(locations.map(l => ({ lat: l.lat, lng: l.lng })));
    map.enablePicker(onPick);
  } catch (err) {
    showMessage($('map-note'), 'error', 'The map could not load. You can still choose a location from the list.');
  }
})();