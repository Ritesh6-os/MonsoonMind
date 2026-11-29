(async function () {
  'use strict';
  const { el, formatAge, formatDateTime, showMessage } = MM.util;
  const $ = id => document.getElementById(id);

  const TYPE_LABEL = { BLOCKAGE: 'Blocked drain', FLOODING: 'Flooding', STANDING_WATER: 'Standing water' };
  const STATUS_TEXT = {
    PENDING: 'Pending: waiting for an official to check it',
    VERIFIED: 'Verified by an official',
    REJECTED: 'Not accepted by an official'
  };
  const STATUS_LABEL = { PENDING: 'Pending', VERIFIED: 'Verified', REJECTED: 'Not accepted' };

  // Loads the AI panel script and styles if this page does not already include them
  function ensureAiAssets() {
    if (!document.querySelector('link[href$="ai.css"]')) {
      const link = document.createElement('link');
      link.rel = 'stylesheet';
      link.href = 'css/ai.css';
      document.head.appendChild(link);
    }
    if (MM.aiPanel) return Promise.resolve();
    return new Promise(resolve => {
      const s = document.createElement('script');
      s.src = 'js/ai-panel.js';
      s.onload = () => resolve();
      s.onerror = () => resolve();
      document.head.appendChild(s);
    });
  }

  const user = await MM.requireRole();
  if (!user) return;

  let locations = [], reports = [];
  try {
    [locations, reports] = await Promise.all([MM.api.getLocations(), MM.api.getMyIncidents()]);
  } catch (err) {
    $('summary').textContent = 'Your reports could not be loaded.';
    showMessage($('page-message'), 'error', err.message);
    return;
  }
  const names = {};
  locations.forEach(l => { names[l.id] = l.name; });

  const count = s => reports.filter(r => r.status === s).length;
  $('summary').textContent = reports.length === 0
    ? 'You have not filed any reports yet.'
    : 'You have filed ' + reports.length + ' report' + (reports.length === 1 ? '' : 's') + ': '
      + count('PENDING') + ' pending, ' + count('VERIFIED') + ' verified, ' + count('REJECTED') + ' not accepted.';

  $('report-list').replaceChildren(...reports.map(r => {
    const card = el('li', { class: 'report-card' });
    card.append(el('div', { class: 'report-card-top' }, [
      el('h3', { text: 'Report #' + r.id + ': ' + (TYPE_LABEL[r.type] || r.type) }),
      el('span', { class: 'status status-' + r.status, text: STATUS_LABEL[r.status] || r.status })]));
    card.append(el('p', { class: 'meta',
      text: (names[r.locationId] || 'Location ' + r.locationId) + ' · filed ' + formatDateTime(r.reportedAt) + ' (' + formatAge(r.ageMinutes) + ')' }));
    card.append(el('p', { text: STATUS_TEXT[r.status] || '' }));
    if (r.duplicateOf) card.append(el('p', { text: 'Grouped with report #' + r.duplicateOf + ' (same problem reported nearby).' }));
    if (r.depthCm != null) card.append(el('p', { text: 'Depth estimate: ' + r.depthCm + ' cm' }));
    if (r.description) card.append(el('p', { text: r.description }));
    if (r.imageHint) card.append(el('p', { class: 'hint-text', text: r.imageHint }));
    if (!MM_CONFIG.USE_MOCK) {
      const aiBox = el('div', { class: 'ai-panel' });
      const aiBtn = el('button', { type: 'button', class: 'btn btn-small', text: 'AI situation report' });
      aiBtn.addEventListener('click', async () => {
        aiBtn.disabled = true;
        try {
          await ensureAiAssets();
          if (MM.aiPanel) {
            await MM.aiPanel.load(r.id, aiBox, false);
          } else {
            aiBox.replaceChildren(el('p', { class: 'ai-error', text: 'The AI panel script (js/ai-panel.js) could not be loaded.' }));
          }
        } finally {
          aiBtn.disabled = false;
        }
      });
      card.append(el('div', { class: 'btn-row' }, [
        el('a', { class: 'btn btn-small', href: MM_CONFIG.API_BASE + '/incidents/' + encodeURIComponent(r.id) + '/pdf',
                  text: 'Download complaint as PDF' }),
        aiBtn]));
      card.append(aiBox);
    }
    return card;
  }));
})();