(async function () {
  'use strict';
  const { el, formatAge, formatDateTime, showMessage } = MM.util;
  const $ = id => document.getElementById(id);

  const TYPE_LABEL = { BLOCKAGE: 'Blocked drain', FLOODING: 'Flooding', STANDING_WATER: 'Standing water' };
  const WO_LABEL = { OPEN: 'Open', IN_PROGRESS: 'In progress', DONE: 'Done' };
  const WO_SYMBOL = { OPEN: '\u25CB', IN_PROGRESS: '\u25D0', DONE: '\u25CF' };

  let names = {};
  let pending = [];
  let orders = [];

  const say = text => { $('action-status').textContent = text; };
  const oneDecimal = n => (n == null || Number.isNaN(Number(n)) ? 'n/a' : Number(n).toFixed(1));
  const placeName = (id, fallback) => fallback || names[id] || ('Location ' + id);
  const timeOf = v => (typeof v === 'number' ? v : (Date.parse(v) || 0));

  /* ------------------------------------------------------------ pending reports */

  function pendingCard(r) {
    const card = el('li', { class: 'report-card' });
    card.append(el('div', { class: 'report-card-top' }, [
      el('h3', { text: 'Report #' + r.id + ': ' + (TYPE_LABEL[r.type] || r.type) }),
      el('span', { class: 'status status-PENDING', text: 'Pending' })]));
    card.append(el('p', { class: 'meta',
      text: placeName(r.locationId) + ' \u00B7 filed ' + formatDateTime(r.reportedAt) + ' (' + formatAge(r.ageMinutes) + ')' }));
    if (r.duplicateOf) card.append(el('p', { text: 'Grouped with report #' + r.duplicateOf + ' (same problem reported nearby).' }));
    if (r.depthCm != null) card.append(el('p', { text: 'Depth estimate from the reporter: ' + r.depthCm + ' cm' }));
    if (r.description) card.append(el('p', { text: r.description }));
    if (r.photoFile) {
      card.append(el('img', { class: 'admin-photo', src: MM.api.photoUrl(r.id),
        alt: 'Photo attached to report #' + r.id, loading: 'lazy' }));
    }
    if (r.imageHint) card.append(el('p', { class: 'hint-text', text: r.imageHint }));

    const aiBox = el('div', { class: 'ai-panel' });
    const verifyBtn = el('button', { type: 'button', class: 'btn btn-small btn-primary', text: 'Verify report' });
    const rejectBtn = el('button', { type: 'button', class: 'btn btn-small', text: 'Reject' });
    const aiBtn = el('button', { type: 'button', class: 'btn btn-small', text: 'AI assessment' });
    const decisionButtons = [verifyBtn, rejectBtn];

    verifyBtn.addEventListener('click', () => decide(r, 'verify', decisionButtons));
    rejectBtn.addEventListener('click', () => decide(r, 'reject', decisionButtons));

    let aiLoaded = false;
    aiBtn.addEventListener('click', async () => {
      aiBtn.disabled = true;
      try {
        if (MM.aiPanel) {
          await MM.aiPanel.load(r.id, aiBox, aiLoaded);
          aiLoaded = true;
        } else {
          aiBox.replaceChildren(el('p', { class: 'ai-error', text: 'The AI panel script (js/ai-panel.js) could not be loaded.' }));
        }
      } finally {
        aiBtn.disabled = false;
        aiBtn.textContent = aiLoaded ? 'Redo AI assessment' : 'AI assessment';
      }
    });

    card.append(el('div', { class: 'btn-row' }, [verifyBtn, rejectBtn, aiBtn]));
    card.append(aiBox);
    return card;
  }

  async function decide(r, action, buttons) {
    if (action === 'reject' && !confirm('Reject report #' + r.id + '? The citizen will see it as not accepted.')) return;
    buttons.forEach(b => { b.disabled = true; });
    $('page-message').replaceChildren();
    try {
      if (action === 'verify') await MM.api.verifyIncident(r.id);
      else await MM.api.rejectIncident(r.id);
      pending = pending.filter(x => x.id !== r.id);
      renderPending();
      say('Report #' + r.id + (action === 'verify' ? ' verified.' : ' rejected.'));
    } catch (err) {
      showMessage($('page-message'), 'error', err.message);
      buttons.forEach(b => { b.disabled = false; });
    }
  }

  function renderPending() {
    const list = $('pending-list');
    $('pending-count').textContent = pending.length;
    if (pending.length === 0) {
      list.replaceChildren(el('li', { class: 'muted', text: 'No reports are waiting for review.' }));
      return;
    }
    list.replaceChildren(...pending.map(pendingCard));
  }

  /* ------------------------------------------------------------ work orders */

  function orderCard(w) {
    const card = el('li', { class: 'report-card' });
    card.append(el('div', { class: 'report-card-top' }, [
      el('h3', { text: w.title || ('Work order #' + w.id) }),
      el('span', { class: 'wo-status wo-' + w.status,
        text: (WO_SYMBOL[w.status] || '') + ' ' + (WO_LABEL[w.status] || w.status) })]));
    card.append(el('p', { class: 'meta',
      text: placeName(w.locationId, w.locationName) + ' \u00B7 priority ' + oneDecimal(w.priority)
        + ' \u00B7 created ' + formatDateTime(w.createdAt) }));

    if (w.status === 'DONE') {
      if (w.completedAt) card.append(el('p', { text: 'Completed ' + formatDateTime(w.completedAt) + '.' }));
      if (w.riskBefore != null && w.riskAfter != null) {
        card.append(el('p', { text: 'Risk score: ' + oneDecimal(w.riskBefore) + ' before the repair, '
          + oneDecimal(w.riskAfter) + ' after.' }));
      } else {
        card.append(el('p', { class: 'hint-text', text: 'The risk score after the repair has not been recorded yet.' }));
      }
      return card;
    }

    const next = w.status === 'OPEN' ? 'IN_PROGRESS' : 'DONE';
    const label = w.status === 'OPEN' ? 'Start work' : 'Mark as done';
    const btn = el('button', { type: 'button', class: 'btn btn-small btn-primary', text: label });
    btn.addEventListener('click', () => moveOrder(w, next, btn));
    card.append(el('div', { class: 'btn-row' }, [btn]));
    return card;
  }

  async function moveOrder(w, next, btn) {
    if (next === 'DONE' && !confirm('Mark "' + (w.title || 'this work order') + '" as done? This records the repair as finished.')) return;
    btn.disabled = true;
    $('page-message').replaceChildren();
    try {
      const updated = await MM.api.setWorkOrderStatus(w.id, next);
      orders = orders.map(o => (o.id === w.id ? updated : o));
      renderOrders();
      say(next === 'DONE' ? 'Work order marked as done.' : 'Work started.');
    } catch (err) {
      showMessage($('page-message'), 'error', err.message);
      btn.disabled = false;
    }
  }

  function renderOrders() {
    const active = orders.filter(w => w.status !== 'DONE').sort((a, b) => b.priority - a.priority);
    const done = orders.filter(w => w.status === 'DONE').sort((a, b) => timeOf(b.completedAt) - timeOf(a.completedAt));
    $('active-count').textContent = active.length;
    $('done-count').textContent = done.length;
    $('active-list').replaceChildren(...(active.length
      ? active.map(orderCard) : [el('li', { class: 'muted', text: 'No active work orders.' })]));
    $('done-list').replaceChildren(...(done.length
      ? done.map(orderCard) : [el('li', { class: 'muted', text: 'Nothing has been completed yet.' })]));
  }

  /* ------------------------------------------------------------ load */

  async function loadAll() {
    $('page-message').replaceChildren();
    say('');
    try {
      const [locs, incs, wos] = await Promise.all([
        MM.api.getLocations(),
        MM.api.getIncidents({ status: 'PENDING' }),
        MM.api.getWorkOrders()
      ]);
      names = {};
      (locs || []).forEach(l => { names[l.id] = l.name; });
      pending = (incs || []).filter(r => r.status === 'PENDING').sort((a, b) => b.ageMinutes - a.ageMinutes);
      orders = wos || [];
      renderPending();
      renderOrders();
      $('loaded-at').textContent = 'Loaded ' + new Date().toLocaleTimeString();
    } catch (err) {
      if (err.status === 403) {
        showMessage($('page-message'), 'error',
          'This page is for officials and admins. Log out and sign in with an official account.');
      } else {
        showMessage($('page-message'), 'error', err.message || 'The page could not be loaded.');
      }
    }
  }

  $('refresh').addEventListener('click', loadAll);
  await loadAll();
})();