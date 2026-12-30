/* Storage, sign-in and downloads for the standalone site. The page talks to window.claude.use(name). */
(() => {
  const cfg = window.DAY_CASH_FIREBASE, KEY = 'dc-local';
  const $ = i => document.getElementById(i);
  const ready = new Promise(r => document.readyState === 'loading' ? addEventListener('DOMContentLoaded', r) : r());

  /* the Android app adds DayCashAndroid; only this site's address can reach it */
  const android = window.DayCashAndroid;
  const phone = android && { state: null, onstate: null, post: m => android.postMessage(JSON.stringify(m)) };
  if (phone) android.onmessage = e => { try { phone.state = JSON.parse(e.data); phone.onstate?.(); } catch {} };

  const downloads = {
    async save({ filename, data }) {
      const type = { ics: 'text/calendar', csv: 'text/csv', json: 'application/json' }[filename.split('.').pop()] || 'text/plain';
      if (phone && typeof data === 'string') { phone.post({ type: 'save', filename, mime: type, data }); return { status: 'saved' }; }
      const a = document.createElement('a');
      a.href = URL.createObjectURL(new Blob([data], { type: type + ';charset=utf-8' }));
      a.download = filename;
      document.body.append(a); a.click(); a.remove();
      setTimeout(() => URL.revokeObjectURL(a.href), 60000);
      return { status: 'saved' };
    }
  };

  /* data on this device */
  const readLocal = () => { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch { return {}; } };
  const localDb = () => {
    const subs = new Set(), fire = () => subs.forEach(f => f());
    addEventListener('storage', e => { if (e.key === KEY) fire(); });
    const change = fn => { const s = readLocal(); fn(s); localStorage.setItem(KEY, JSON.stringify(s)); fire(); };
    const meta = { fromCache: false, hasPendingWrites: false };
    const sub = f => { subs.add(f); queueMicrotask(f); return () => subs.delete(f); };
    const snap = (p, d) => ({ id: p.split('/').pop(), exists: !!d, data: () => d, metadata: meta });
    return {
      doc: p => ({
        set: async d => change(s => { s[p] = d; }),
        update: async d => change(s => { if (!s[p]) throw { code: 'invalid_argument' }; s[p] = { ...s[p], ...d }; }),
        delete: async () => change(s => { delete s[p]; }),
        onSnapshot: next => sub(() => next(snap(p, readLocal()[p])))
      }),
      collection: c => ({
        onSnapshot: next => sub(() => {
          const s = readLocal(), docs = Object.keys(s).filter(k => k.startsWith(c + '/')).map(k => snap(k, s[k]));
          next({ docs, empty: !docs.length, metadata: meta });
        })
      })
    };
  };

  /* sign-in and sync */
  const words = {
    'auth/invalid-credential': 'That email and password don\'t match.', 'auth/wrong-password': 'That email and password don\'t match.', 'auth/user-not-found': 'No account uses that email. Create one below.',
    'auth/email-already-in-use': 'That email already has an account. Sign in instead.', 'auth/weak-password': 'Use at least 6 characters for the password.',
    'auth/invalid-email': 'Check the email address.', 'auth/missing-password': 'Enter your password.', 'auth/missing-email': 'Enter your email address.',
    'auth/network-request-failed': 'No connection. Check your internet and try again.', 'auth/too-many-requests': 'Too many tries. Wait a few minutes, then try again.',
    'auth/operation-not-allowed': 'New accounts are turned off for this site.', 'auth/admin-restricted-operation': 'New accounts are turned off for this site.'
  };
  const signIn = async S => {
    await ready;
    const d = document.createElement('dialog');
    d.setAttribute('aria-labelledby', 'si-h');
    d.innerHTML = '<form id="si-f"><h2 id="si-h">Sign in to Day and cash</h2><p>Use the same account on each phone and computer to see the same tasks and money.</p><label>Email<input id="si-e" type="email" autocomplete="username"></label><label>Password<input id="si-p" type="password" autocomplete="current-password"></label><p class="err" id="si-m" role="alert" hidden></p><div class="foot"><button class="main">Sign in</button><button type="button" class="quiet" id="si-n">Create account</button></div><button type="button" id="si-r" style="justify-self:start;padding-left:0">Forgot password</button></form>';
    document.body.append(d);
    d.addEventListener('cancel', e => e.preventDefault());
    const say = m => { $('si-m').textContent = m; $('si-m').hidden = !m; };
    const go = async fn => {
      say(''); const b = [...d.querySelectorAll('button')]; b.forEach(x => x.disabled = true);
      try { await fn($('si-e').value.trim(), $('si-p').value); } catch (e) { say(words[e.code] || 'That didn\'t work. Try again.'); }
      b.forEach(x => x.disabled = false);
    };
    $('si-f').addEventListener('submit', e => { e.preventDefault(); go(S.signIn); });
    $('si-n').onclick = () => go(S.create);
    $('si-r').onclick = () => go(async e => { await S.reset(e); say('If that email has an account, a reset link is on its way.'); });
    d.showModal();
    return d;
  };
  const cloud = async () => {
    const S = (await import('./sync.js')).open(cfg);
    let box, user;
    await new Promise(ok => S.onUser(async u => {
      if (u && !user) { user = u; box?.remove(); ok(); }
      else if (!u && user) { phone?.post({ type: 'signout' }); location.reload(); }
      else if (!u && !box) { phone?.post({ type: 'signout' }); box = true; box = await signIn(S); }
    }));
    /* lets the app fetch tasks added on other devices, so it can ring for them */
    phone?.post({ type: 'auth', uid: user.uid, refreshToken: user.refreshToken, apiKey: cfg.apiKey, projectId: cfg.projectId });
    /* bring along anything saved on this device before sync was turned on */
    const old = readLocal(), keys = Object.keys(old);
    if (keys.length) {
      await Promise.all(keys.map(k => S.db.doc(k.replace('data/users/local/', `data/users/${user.uid}/`)).set(old[k])));
      localStorage.setItem(KEY + '-moved', localStorage.getItem(KEY)); localStorage.removeItem(KEY);
    }
    await ready;
    const a = $('s-acct'), p = document.createElement('p'), b = document.createElement('button');
    a.innerHTML = '<h3>Account</h3>'; p.textContent = 'Signed in as ' + user.email + '. Your data syncs to every device you sign in on.'; p.style.marginBlock = '4px 10px';
    b.className = 'quiet'; b.type = 'button'; b.textContent = 'Sign out'; b.onclick = () => S.signOut(); a.append(p, b); a.hidden = false;
    return { db: S.db, user: { id: async () => user.uid } };
  };
  const device = async () => {
    navigator.storage?.persist?.().catch(() => {});
    await ready;
    $('s-acct').innerHTML = '<h3>Where your data is</h3><p style="margin-top:4px">Saved on this device only. Other devices won\'t see it, and clearing this browser\'s data removes it, so download a backup now and then.</p>';
    $('s-acct').hidden = false;
    return { db: localDb(), user: { id: async () => 'local' } };
  };
  const store = cfg ? cloud() : device();
  store.catch(e => console.error(e));
  window.claude = { standalone: true, phone, use: async n => n === 'downloads' ? downloads : n === 'db' || n === 'user' ? (await store)[n] : null };
  if ('serviceWorker' in navigator && location.protocol !== 'file:') addEventListener('load', () => navigator.serviceWorker.register('sw.js').catch(() => {}));
})();
