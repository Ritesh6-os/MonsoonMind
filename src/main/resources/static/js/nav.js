(function (global) {
  'use strict';
  const MM = global.MM;
  const { el } = MM.util;

  const LINKS = [
    { href: 'index.html',      label: 'Map' },
    { href: 'report.html',     label: 'Report flooding', roles: ['CITIZEN'], guestVisible: true },
    { href: 'my-reports.html', label: 'My reports',      roles: ['CITIZEN'] },
    { href: 'admin.html',      label: 'Dashboard',       roles: ['OFFICIAL', 'ADMIN'] },
    { href: 'explain.html',    label: 'How scores work' }
  ];

  const currentPage = () => location.pathname.split('/').pop() || 'index.html';
  function visible(link, user) {
    if (!link.roles) return true;
    if (!user) return !!link.guestVisible;
    return link.roles.includes(user.role);
  }

  async function logout() {
    try { await MM.api.logout(); } catch (e) { /* ignore: leave page anyway */ }
    location.href = 'index.html';
  }

  function renderNav(user) {
    const host = document.getElementById('site-nav');
    if (!host) return;
    const page = currentPage();

    const list = el('ul', { class: 'nav-list' });
    LINKS.filter(l => visible(l, user)).forEach(l =>
      list.append(el('li', {}, el('a', { href: l.href, text: l.label, 'aria-current': l.href === page ? 'page' : null }))));

    const right = el('div', { class: 'nav-user' });
    if (user) {
      right.append(el('span', { class: 'nav-who', text: `${user.name} (${user.role})` }),
                   el('button', { type: 'button', class: 'btn btn-small', text: 'Log out', onclick: logout }));
    } else {
      right.append(el('a', { href: 'login.html', text: 'Log in' }),
                   el('a', { href: 'register.html', class: 'btn btn-small', text: 'Register' }));
    }

    const nav = el('nav', { id: 'main-nav', class: 'nav-menu', 'aria-label': 'Main' }, [list, right]);
    const toggle = el('button', { type: 'button', class: 'nav-toggle', 'aria-expanded': 'false',
                                  'aria-controls': 'main-nav', 'aria-label': 'Toggle menu', text: '☰' });
    toggle.addEventListener('click', () => {
      toggle.setAttribute('aria-expanded', String(nav.classList.toggle('open')));
    });

    host.replaceChildren(el('div', { class: 'nav-bar' }, [
      el('a', { href: 'index.html', class: 'brand', text: 'MonsoonMind' }), toggle, nav]));
    if (global.MM_CONFIG.USE_MOCK) {
      host.append(el('div', { class: 'mock-banner', role: 'status',
                              text: 'Demo mode: showing mock data, not a live backend.' }));
    }
  }

  function renderFooter() {
    const f = document.getElementById('site-footer');
    if (!f) return;
    f.replaceChildren(el('p', { class: 'disclaimer', text:
      'MonsoonMind is a student prototype for a fictional "Demo City". Risk scores are illustrative decision support ' +
      'based on simulated data. They are not official flood warnings. In an emergency, follow official local guidance.' }));
  }

  const domReady = () => document.readyState === 'loading'
    ? new Promise(r => document.addEventListener('DOMContentLoaded', r)) : Promise.resolve();

  // Pages do: const user = await MM.ready;
  MM.ready = (async () => {
    await domReady();
    let user = null;
    try { user = await MM.api.getMe(); } catch (e) { console.warn('Could not load session:', e.message); }
    MM.user = user;
    renderNav(user);
    renderFooter();
    return user;
  })();

  // Route guard: const user = await MM.requireRole(['OFFICIAL','ADMIN']); if (!user) return;
  MM.requireRole = async function (roles) {
    const user = await MM.ready;
    if (!user) {
      location.replace('login.html?next=' + encodeURIComponent(currentPage() + location.search));
      return null;
    }
    if (roles && !roles.includes(user.role)) { location.replace('index.html'); return null; }
    return user;
  };
})(window);