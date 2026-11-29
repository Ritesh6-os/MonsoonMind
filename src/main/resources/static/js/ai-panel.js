(function (global) {
  'use strict';
  const MM = (global.MM = global.MM || {});
  // Looked up when used, so this file works as long as util.js has loaded by then
  const el = (...args) => MM.util.el(...args);

  const LEVEL_TEXT = {
    LOW: '\u25CF Low', MODERATE: '\u25B2 Moderate', HIGH: '\u25C6 High', CRITICAL: '\u25A0 Critical',
    UNKNOWN: 'Not enough evidence'
  };
  const ROAD_TEXT = {
    passable: 'Road looks passable', difficult: 'Road looks difficult to pass',
    impassable: 'Road looks impassable', unknown: 'Road passability unknown'
  };

  function list(items) {
    return el('ul', { class: 'ai-list' }, items.map(t => el('li', { text: t })));
  }
  function section(title, items) {
    if (!Array.isArray(items) || items.length === 0) return null;
    return el('div', { class: 'ai-section' }, [el('h4', { text: title }), list(items)]);
  }
  const yesNo = v => (v === true ? 'yes' : v === false ? 'no' : 'unknown');

  // Spring Security's CSRF token lives in the XSRF-TOKEN cookie; the server wants it back in a header on POST requests
  function csrfHeaders() {
    const m = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);
    return m ? { 'X-XSRF-TOKEN': decodeURIComponent(m[1]) } : {};
  }

  function render(box, d) {
    const parts = [];
    parts.push(el('h3', { text: 'AI assessment (draft, not verified)' }));

    // Score
    const lvl = LEVEL_TEXT[d.severityLevel] ? d.severityLevel : 'UNKNOWN';
    parts.push(el('div', { class: 'ai-score' }, [
      el('span', { class: 'ai-level ai-level-' + lvl, text: LEVEL_TEXT[lvl] }),
      el('span', { class: 'ai-score-num',
        text: d.severity != null ? d.severity + '/100 photo severity (provisional)' : 'No score: not enough evidence' })
    ]));

    // Depth and observations
    const facts = [];
    if (d.depthMinCm != null) {
      let t = 'Estimated water depth: ' + d.depthMinCm + (d.depthMaxCm !== d.depthMinCm ? '\u2013' + d.depthMaxCm : '') + ' cm';
      t += ' (confidence: ' + (d.depthConfidence || 'low') + (d.referenceObject ? ', scale from: ' + d.referenceObject : '') + ')';
      facts.push(t);
    } else {
      facts.push('Water depth could not be judged from the photo.');
    }
    if (d.depthUsedCm != null) facts.push('Depth used in the score: about ' + d.depthUsedCm + ' cm');
    facts.push(ROAD_TEXT[d.roadPassable] || ROAD_TEXT.unknown);
    facts.push('Drain blocked: ' + yesNo(d.drainBlocked) + '. Debris visible: ' + yesNo(d.debrisVisible) + '.');
    parts.push(list(facts));
    if (d.summary) parts.push(el('p', { class: 'hint-text', text: 'Photo: ' + d.summary }));

    // Report
    const r = d.report;
    if (r) {
      parts.push(el('h3', { text: d.reportFromAi ? 'Situation report (AI draft)' : 'Situation report (standard template)' }));
      if (r.situation) parts.push(el('p', { text: r.situation }));
      parts.push(section('Evidence', r.evidence));
      parts.push(section('Immediate actions', r.immediateActions));
      parts.push(section('Short-term actions', r.shortTermActions));
      parts.push(section('Longer-term actions', r.longerTermActions));
      parts.push(section('Who should act', r.responsibleTeams));
      parts.push(section('Advice for residents', r.publicSafetyAdvice));
    }

    // Data quality + disclaimer
    parts.push(section('Data-quality notes', d.flags));
    parts.push(el('p', { class: 'ai-disclaimer', text: r && r.caveat ? r.caveat : d.disclaimer }));

    box.replaceChildren(...parts.filter(Boolean));
  }

  async function load(id, box, refresh) {
    if (!box) return;
    if (global.MM_CONFIG && global.MM_CONFIG.USE_MOCK) {
      box.replaceChildren(el('p', { class: 'muted', text: 'The AI assessment needs the real backend (mock mode is on).' }));
      return;
    }
    box.replaceChildren(el('p', { class: 'muted', 'aria-live': 'polite',
      text: 'Analysing the photo and writing a report. This can take up to a minute...' }));
    try {
      const res = await fetch(global.MM_CONFIG.API_BASE + '/incidents/' + encodeURIComponent(id) +
        '/ai-assessment' + (refresh ? '?refresh=true' : ''),
        { method: 'POST', credentials: 'include', headers: csrfHeaders() });
      let data = null;
      try { data = await res.json(); } catch (e) { /* not JSON */ }
      if (!res.ok) {
        const hint = res.status === 403 ? ' (HTTP 403)' : '';
        throw new Error(((data && data.message) || 'The AI assessment could not be created (HTTP ' + res.status + ').') + hint);
      }
      render(box, data);
    } catch (err) {
      box.replaceChildren(el('p', { class: 'ai-error', text: err.message }));
    }
  }

  MM.aiPanel = { load, render };
})(window);