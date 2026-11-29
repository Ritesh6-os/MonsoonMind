(function (global) {
  'use strict';
  const MM = (global.MM = global.MM || {});
  const cfg = global.MM_CONFIG;
  const FALLBACK_KEY = 'mm_map_fallback';
  const LEAFLET = 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/';

  function loadScript(src) {
    return new Promise((resolve, reject) => {
      const s = document.createElement('script');
      s.src = src; s.async = true;
      s.onload = resolve;
      s.onerror = () => reject(new Error('Could not load ' + src));
      document.head.append(s);
    });
  }
  function loadCss(href) {
    return new Promise(resolve => {
      const l = document.createElement('link');
      l.rel = 'stylesheet'; l.href = href;
      l.onload = l.onerror = resolve;
      document.head.append(l);
    });
  }

  /* ---------- Marker artwork (constants only, no user text) ---------- */
  function pinSvg(level, hollow) {
    const L = MM.util.levelInfo(level);
    const fill = hollow ? '#ffffff' : L.color;
    const stroke = hollow ? L.color : '#ffffff';
    const glyph = hollow ? L.color : L.textColor;
    return '<svg xmlns="http://www.w3.org/2000/svg" width="34" height="44" viewBox="0 0 34 44">' +
      '<path d="M17 43C17 43 3 28 3 17a14 14 0 0 1 28 0c0 11-14 26-14 26z" fill="' + fill + '" stroke="' + stroke +
      '" stroke-width="2.5"' + (hollow ? ' stroke-dasharray="4 3"' : '') + '/>' +
      '<text x="17" y="22" text-anchor="middle" font-family="Arial,sans-serif" font-size="14" font-weight="700" fill="' +
      glyph + '">' + L.icon + '</text></svg>';
  }
  function dotSvg(verified, old) {
    return '<svg xmlns="http://www.w3.org/2000/svg" width="20" height="20" viewBox="0 0 20 20" opacity="' + (old ? 0.5 : 1) + '">' +
      '<circle cx="10" cy="10" r="7" fill="' + (verified ? '#0B4457' : '#ffffff') + '" stroke="#0B4457" stroke-width="2.5"' +
      (verified ? '' : ' stroke-dasharray="3 2.5"') + '/></svg>';
  }
  // The pin a citizen drops on the report page: a teal pin with a water drop
  function pickerSvg() {
    return '<svg xmlns="http://www.w3.org/2000/svg" width="34" height="44" viewBox="0 0 34 44">' +
      '<path d="M17 43C17 43 3 28 3 17a14 14 0 0 1 28 0c0 11-14 26-14 26z" fill="#0B4457" stroke="#ffffff" stroke-width="2.5"/>' +
      '<path d="M17 8c3.5 4.5 6.5 7.5 6.5 11a6.5 6.5 0 0 1-13 0c0-3.5 3-6.5 6.5-11z" fill="#ffffff"/></svg>';
  }
  const svgUrl = svg => 'data:image/svg+xml;charset=UTF-8,' + encodeURIComponent(svg);

  /* ---------- Google Maps ---------- */
  async function createGoogle(container) {
    await new Promise((resolve, reject) => {
      global.__mmGmapsReady = resolve;
      // Google calls this when the key is invalid, restricted, or billing is off.
      global.gm_authFailure = () => {
        try { sessionStorage.setItem(FALLBACK_KEY, '1'); } catch (e) { /* ignore */ }
        location.reload();
      };
      loadScript('https://maps.googleapis.com/maps/api/js?key=' + encodeURIComponent(cfg.GOOGLE_MAPS_API_KEY) +
                 '&callback=__mmGmapsReady').catch(reject);
    });
    const gm = global.google.maps;
    const map = new gm.Map(container, { center: cfg.MAP_CENTER, zoom: cfg.MAP_ZOOM, mapTypeControl: false,
                                        streetViewControl: false, clickableIcons: false });
    const info = new gm.InfoWindow();
    const vis = {}, items = {};
    const isVis = g => vis[g] !== false;
    const track = (g, x) => (items[g] = items[g] || []).push(x);

    // Report-page picker: one draggable pin that the citizen places by clicking the map
    let pickerMarker = null, pickerCb = null;
    function setPicker(lat, lng, notify) {
      const pos = { lat, lng };
      if (!pickerMarker) {
        pickerMarker = new gm.Marker({
          position: pos, map, draggable: true, zIndex: 999, title: 'Report location (drag to adjust)',
          icon: { url: svgUrl(pickerSvg()), scaledSize: new gm.Size(34, 44), anchor: new gm.Point(17, 44) } });
        pickerMarker.addListener('dragend', () => {
          const p = pickerMarker.getPosition();
          if (pickerCb) pickerCb({ lat: p.lat(), lng: p.lng() });
        });
      } else {
        pickerMarker.setPosition(pos);
      }
      if (notify && pickerCb) pickerCb({ lat, lng });
    }

    return {
      name: 'google',
      addMarker(o) {
        const m = new gm.Marker({
          position: { lat: o.lat, lng: o.lng }, title: o.title, zIndex: o.z || 1,
          icon: { url: svgUrl(o.icon.svg), scaledSize: new gm.Size(o.icon.w, o.icon.h),
                  anchor: new gm.Point(o.icon.w / 2, o.icon.anchorY) },
          map: isVis(o.group) ? map : null });
        const open = () => { info.setContent(o.popup); info.open({ map, anchor: m }); };
        m.addListener('click', open);
        track(o.group, m);
        return { open() { map.panTo(m.getPosition()); if (map.getZoom() < 15) map.setZoom(15); open(); } };
      },
      addCircle(o) {
        const c = new gm.Circle({ center: { lat: o.lat, lng: o.lng }, radius: o.radius, strokeColor: o.color,
                                  strokeWeight: 2, fillColor: o.color, fillOpacity: 0.15, map: isVis(o.group) ? map : null });
        c.addListener('click', e => { info.setContent(o.popup); info.setPosition(e.latLng); info.open({ map }); });
        track(o.group, c);
      },
      setGroupVisible(g, v) { vis[g] = v; (items[g] || []).forEach(x => x.setMap(v ? map : null)); },
      clear() {
        info.close();
        Object.values(items).forEach(list => list.forEach(x => x.setMap(null)));
        Object.keys(items).forEach(k => delete items[k]);
      },
      fitBounds(points) {
        if (!points.length) return;
        if (points.length === 1) { map.setCenter(points[0]); return; }
        const b = new gm.LatLngBounds();
        points.forEach(p => b.extend(p));
        map.fitBounds(b, 60);
      },
      enablePicker(cb) {
        pickerCb = cb;
        map.addListener('click', e => setPicker(e.latLng.lat(), e.latLng.lng(), true));
      },
      setPicker,
      panTo(lat, lng, zoom) {
        map.panTo({ lat, lng });
        if (zoom && map.getZoom() < zoom) map.setZoom(zoom);
      }
    };
  }

  /* ---------- Leaflet + OpenStreetMap (fallback) ---------- */
  async function createLeaflet(container) {
    await Promise.all([loadCss(LEAFLET + 'leaflet.css'), loadScript(LEAFLET + 'leaflet.js')]);
    const L = global.L;
    const map = L.map(container).setView([cfg.MAP_CENTER.lat, cfg.MAP_CENTER.lng], cfg.MAP_ZOOM);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',
      { maxZoom: 19, attribution: '&copy; OpenStreetMap contributors' }).addTo(map);
    const vis = {}, items = {};
    const isVis = g => vis[g] !== false;
    const track = (g, x) => (items[g] = items[g] || []).push(x);

    let pickerMarker = null, pickerCb = null;
    function setPicker(lat, lng, notify) {
      if (!pickerMarker) {
        pickerMarker = L.marker([lat, lng], {
          draggable: true, zIndexOffset: 1000, title: 'Report location (drag to adjust)', alt: 'Report location',
          icon: L.divIcon({ className: 'mm-pin', html: pickerSvg(), iconSize: [34, 44], iconAnchor: [17, 44] })
        }).addTo(map);
        pickerMarker.on('dragend', () => {
          const p = pickerMarker.getLatLng();
          if (pickerCb) pickerCb({ lat: p.lat, lng: p.lng });
        });
      } else {
        pickerMarker.setLatLng([lat, lng]);
      }
      if (notify && pickerCb) pickerCb({ lat, lng });
    }

    return {
      name: 'leaflet',
      addMarker(o) {
        const m = L.marker([o.lat, o.lng], {
          title: o.title, alt: o.title, zIndexOffset: (o.z || 1) * 100,
          icon: L.divIcon({ className: 'mm-pin', html: o.icon.svg, iconSize: [o.icon.w, o.icon.h],
                            iconAnchor: [o.icon.w / 2, o.icon.anchorY], popupAnchor: [0, -o.icon.anchorY] })
        }).bindPopup(o.popup);
        if (isVis(o.group)) m.addTo(map);
        track(o.group, m);
        return { open() { map.setView(m.getLatLng(), Math.max(map.getZoom(), 15)); m.openPopup(); } };
      },
      addCircle(o) {
        const c = L.circle([o.lat, o.lng], { radius: o.radius, color: o.color, weight: 2, fillOpacity: 0.15 }).bindPopup(o.popup);
        if (isVis(o.group)) c.addTo(map);
        track(o.group, c);
      },
      setGroupVisible(g, v) { vis[g] = v; (items[g] || []).forEach(x => (v ? x.addTo(map) : x.remove())); },
      clear() {
        Object.values(items).forEach(list => list.forEach(x => x.remove()));
        Object.keys(items).forEach(k => delete items[k]);
      },
      fitBounds(points) {
        if (!points.length) return;
        map.fitBounds(L.latLngBounds(points.map(p => [p.lat, p.lng])), { padding: [50, 50] });
      },
      enablePicker(cb) {
        pickerCb = cb;
        map.on('click', e => setPicker(e.latlng.lat, e.latlng.lng, true));
      },
      setPicker,
      panTo(lat, lng, zoom) {
        map.setView([lat, lng], Math.max(map.getZoom(), zoom || 0));
      }
    };
  }

  /* ---------- Provider choice ---------- */
  async function create(container) {
    if (MM.util.qs('map') === 'google') { try { sessionStorage.removeItem(FALLBACK_KEY); } catch (e) { /* ignore */ } }
    let reason = null, impl = null;
    if (cfg.MAP_PROVIDER === 'google') {
      let rejected = false;
      try { rejected = sessionStorage.getItem(FALLBACK_KEY) === '1'; } catch (e) { /* ignore */ }
      if (!cfg.GOOGLE_MAPS_API_KEY) reason = 'no Google Maps API key is set in js/config.js';
      else if (rejected) reason = 'Google rejected the API key (check the key, its referrer restrictions and billing)';
      else {
        try { impl = await createGoogle(container); }
        catch (e) { reason = 'Google Maps could not be loaded'; }
      }
    }
    if (!impl) impl = await createLeaflet(container);
    impl.fallbackReason = reason;
    return impl;
  }

  MM.map = { create, pinSvg, dotSvg, pickerSvg };
})(window);