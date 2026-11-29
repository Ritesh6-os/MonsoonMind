(function (global) {
  'use strict';
  const MM = (global.MM = global.MM || {});

  /* ---------- Errors (contract: {timestamp,status,error,message}) ---------- */
  const STATUS_TEXT = { 0: 'Network Error', 400: 'Bad Request', 401: 'Unauthorized', 403: 'Forbidden',
                        404: 'Not Found', 409: 'Conflict', 500: 'Internal Server Error' };
  class ApiError extends Error {
    constructor(status, message, error, timestamp) {
      super(message || 'Request failed');
      this.name = 'ApiError';
      this.status = status;
      this.error = error || STATUS_TEXT[status] || 'Error';
      this.timestamp = timestamp || new Date().toISOString();
    }
  }

  /* ---------- XSS safety ---------- */
  const HTML_ESC = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;', '`': '&#96;' };
  // Use for ANY user/API text that goes into an HTML string (innerHTML, Leaflet popups).
  function escapeHtml(value) {
    return String(value ?? '').replace(/[&<>"'`]/g, ch => HTML_ESC[ch]);
  }

  // Safe DOM builder. Deliberately has NO "html" option: text always goes in as text.
  // el('a', {href:'x', class:'y', text:'Hello', onclick: fn}, [childNodesOrStrings])
  function el(tag, attrs, children) {
    const node = document.createElement(tag);
    for (const [k, v] of Object.entries(attrs || {})) {
      if (v == null || v === false) continue;
      if (k === 'class') node.className = v;
      else if (k === 'text') node.textContent = v;
      else if (k.startsWith('on') && typeof v === 'function') node.addEventListener(k.slice(2).toLowerCase(), v);
      else node.setAttribute(k, v === true ? '' : v);
    }
    for (const c of [].concat(children || [])) {
      if (c == null || c === false) continue;
      node.append(c.nodeType ? c : document.createTextNode(String(c)));
    }
    return node;
  }

  /* ---------- Risk levels (colour-blind-safe: colour + icon + text) ---------- */
  const LEVELS = {
    LOW:      { label: 'Low',      icon: '●', color: '#007A5A', textColor: '#ffffff' },
    MODERATE: { label: 'Moderate', icon: '▲', color: '#F0E442', textColor: '#1a1a1a' },
    HIGH:     { label: 'High',     icon: '◆', color: '#B34700', textColor: '#ffffff' },
    CRITICAL: { label: 'Critical', icon: '■', color: '#6A1B9A', textColor: '#ffffff' },
    UNKNOWN:  { label: 'Unknown',  icon: '?', color: '#6B7280', textColor: '#ffffff' }
  };
  function levelInfo(level) { return LEVELS[level] || LEVELS.UNKNOWN; }
  function levelBadge(level) {
    const key = LEVELS[level] ? level : 'UNKNOWN';
    return `<span class="badge level-${key}"><span aria-hidden="true">${LEVELS[key].icon}</span> ${escapeHtml(LEVELS[key].label)}</span>`;
  }

  /* ---------- Time ---------- */
  const OLD_AFTER_MIN = 120; // reports older than 2h look "older, may not be live"
  function isOld(ageMinutes) { return ageMinutes > OLD_AFTER_MIN; }
  function formatAge(min) {
    if (min == null || isNaN(min)) return 'unknown age';
    min = Math.max(0, Math.round(min));
    if (min < 1) return 'just now';
    if (min < 60) return `${min} min ago`;
    const h = Math.floor(min / 60), m = min % 60;
    if (h < 24) return m ? `${h} h ${m} min ago` : `${h} h ago`;
    return `${Math.floor(h / 24)} d ago`;
  }
  function formatDateTime(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    return isNaN(d) ? '—' : d.toLocaleString();
  }

  /* ---------- Misc ---------- */
  function qs(name) { return new URLSearchParams(location.search).get(name); }
  // Only allow redirects to our own pages (prevents open-redirect after login).
  function safeNextUrl(next) {
    return /^[a-z0-9-]+\.html(\?[\w=&%.-]*)?$/i.test(next || '') ? next : 'index.html';
  }
  // Show a message inside a container using textContent (safe).
  function showMessage(container, kind, text) {
    container.replaceChildren(el('div', { class: `alert alert-${kind}`, role: kind === 'error' ? 'alert' : 'status', text }));
  }

  MM.ApiError = ApiError;
  MM.util = { ApiError, escapeHtml, el, LEVELS, levelInfo, levelBadge, OLD_AFTER_MIN, isOld,
              formatAge, formatDateTime, qs, safeNextUrl, showMessage };
})(window);