(async function () {
  'use strict';
  const { qs, safeNextUrl, showMessage } = MM.util;
  const $ = id => document.getElementById(id);

  const nextParam = qs('next');
  const target = nextParam ? safeNextUrl(nextParam) : 'index.html';
  if (nextParam) $('login-link').href = 'login.html?next=' + encodeURIComponent(target);

  const user = await MM.ready;
  if (user) { location.replace(target); return; }   // already logged in

  $('show-pw').addEventListener('change', e => { $('password').type = e.target.checked ? 'text' : 'password'; });

  function fail(input, message) {
    showMessage($('form-message'), 'error', message);
    input.setAttribute('aria-invalid', 'true');
    input.focus();
  }

  $('register-form').addEventListener('submit', async e => {
    e.preventDefault();
    const name = $('name'), email = $('email'), password = $('password'), btn = $('submit');
    [name, email, password].forEach(i => i.removeAttribute('aria-invalid'));
    $('form-message').replaceChildren();

    if (!name.value.trim()) return fail(name, 'Please enter your name.');
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.value.trim())) return fail(email, 'Please enter a valid email.');
    if (password.value.length < 8) return fail(password, 'Password must be at least 8 characters.');

    btn.disabled = true;
    btn.textContent = 'Creating account…';
    try {
      await MM.api.register(name.value.trim(), email.value.trim(), password.value);
    } catch (err) {
      showMessage($('form-message'), 'error', err.message);
      btn.disabled = false;
      btn.textContent = 'Create account';
      return;
    }
    // Account created: log in straight away
    try {
      await MM.api.login(email.value.trim(), password.value);
      location.replace(target);
    } catch (err) {
      location.replace('login.html');   // account exists, so the user can log in by hand
    }
  });
})();