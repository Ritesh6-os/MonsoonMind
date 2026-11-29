(async function () {
  'use strict';
  const { el, qs, safeNextUrl, showMessage } = MM.util;
  const $ = id => document.getElementById(id);

  const nextParam = qs('next');
  const target = nextParam ? safeNextUrl(nextParam) : 'index.html';

  // keep the ?next= value when switching to the register page
  if (nextParam) $('register-link').href = 'register.html?next=' + encodeURIComponent(target);

  const user = await MM.ready;
  if (user) { location.replace(target); return; }   // already logged in

  // Demo accounts are only shown in mock mode or when running on this computer
  if (MM_CONFIG.USE_MOCK || location.hostname === 'localhost') {
    const rows = [['Citizen', 'citizen@demo.city'], ['Official', 'official@demo.city'], ['Admin', 'admin@demo.city']];
    $('demo-accounts').replaceChildren(el('div', { class: 'demo-box' }, [
      el('strong', { text: 'Demo accounts' }), ' (password for all: ', el('code', { text: 'demo1234' }), ')',
      el('ul', {}, rows.map(([role, email]) => el('li', {}, [role + ': ', el('code', { text: email })])))]));
  }

  $('show-pw').addEventListener('change', e => { $('password').type = e.target.checked ? 'text' : 'password'; });

  function fail(input, message) {
    showMessage($('form-message'), 'error', message);
    input.setAttribute('aria-invalid', 'true');
    input.focus();
  }

  $('login-form').addEventListener('submit', async e => {
    e.preventDefault();
    const email = $('email'), password = $('password'), btn = $('submit');
    [email, password].forEach(i => i.removeAttribute('aria-invalid'));
    $('form-message').replaceChildren();

    if (!email.value.trim()) return fail(email, 'Please enter your email.');
    if (!password.value) return fail(password, 'Please enter your password.');

    btn.disabled = true;
    btn.textContent = 'Logging in…';
    try {
      await MM.api.login(email.value.trim(), password.value);
      location.replace(target);
    } catch (err) {
      showMessage($('form-message'), 'error', err.message);
      password.value = '';
      password.focus();
      btn.disabled = false;
      btn.textContent = 'Log in';
    }
  });
})();