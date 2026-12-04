// Log in, create an account, dashboard and profile.
import { get, post, put, login as apiLogin, session, pageOf, qs, ApiError } from '../api.js';
import {
  html, render, on, values, busy, showFormError, clearFormError, formError, field, toast, fmtDate, fmtDateTime,
  statusBadge, roleBadges, emptyState, titleCase,
} from '../ui.js';
import { navigate, reload } from '../nav.js';

function safeNext(next) {
  return next && next.startsWith('#/') && !next.startsWith('#/login') && !next.startsWith('#/register') ? next : '#/dashboard';
}

export async function login({ el, query }) {
  const next = safeNext(query.get('next'));
  render(el, html`
    <div class="auth-wrap">
      <div class="card"><div class="card-body">
        <h1>Log in</h1>
        <p class="sub">Welcome back to LifeLedger.</p>
        <form class="form" data-form="login" novalidate>
          ${formError()}
          ${field('Email', html`<input type="email" name="email" autocomplete="username" required>`)}
          ${field('Password', html`<input type="password" name="password" autocomplete="current-password" required>`)}
          <button class="btn block lg" type="submit">Log in</button>
        </form>
        <p class="auth-alt">New here? <a href="#/register${next !== '#/dashboard' ? `?next=${encodeURIComponent(next)}` : ''}">Create an account</a></p>
      </div></div>
    </div>`);
  const form = el.querySelector('form');
  form.email.focus();
  on(el, 'submit', '[data-form=login]', async (e) => {
    e.preventDefault();
    clearFormError(form);
    const v = values(form, { emptyAsNull: false });
    if (!v.email || !v.password) {
      showFormError(form, new ApiError(400, { detail: 'Enter your email and password.' }));
      return;
    }
    try {
      await busy(form.querySelector('[type=submit]'), async () => {
        const user = await apiLogin(v.email, v.password);
        toast(`Welcome, ${user.name.split(' ')[0]}.`);
        navigate(next);
      });
    } catch (err) {
      if (err.status === 403) err.message = 'This account has been disabled by an admin.';
      showFormError(form, err);
    }
  });
}

export async function register({ el, query }) {
  const next = safeNext(query.get('next'));
  render(el, html`
    <div class="auth-wrap" style="max-width:560px">
      <div class="card"><div class="card-body">
        <h1>Create your account</h1>
        <p class="sub">Free for sellers, buyers and repair shops.</p>
        <form class="form" data-form="register" novalidate>
          ${formError()}
          ${field('Full name', html`<input name="name" autocomplete="name" maxlength="100" required>`)}
          ${field('Email', html`<input type="email" name="email" autocomplete="email" required>`)}
          ${field('Password', html`<input type="password" name="password" autocomplete="new-password" minlength="8" maxlength="72" required>`,
            'At least 8 characters, with at least one letter and one digit.')}
          <div class="field">
            <span class="label">I want to…</span>
            <div class="choice">
              <label><input type="radio" name="role" value="SELLER" checked><div><b>Sell devices</b><span>Register devices, share their history and transfer them to buyers.</span></div></label>
              <label><input type="radio" name="role" value="BUYER"><div><b>Buy devices</b><span>Check shared histories and accept ownership transfers.</span></div></label>
            </div>
            <span class="hint">Run a repair shop? Create an account, then apply from the Repair shop page.</span>
          </div>
          <button class="btn block lg" type="submit">Create account</button>
        </form>
        <p class="auth-alt">Already registered? <a href="#/login">Log in</a></p>
      </div></div>
    </div>`);
  const form = el.querySelector('form');
  form.name.focus();
  on(el, 'submit', '[data-form=register]', async (e) => {
    e.preventDefault();
    clearFormError(form);
    const v = values(form, { emptyAsNull: false });
    try {
      await busy(form.querySelector('[type=submit]'), async () => {
        await post('/auth/register', v);
        await apiLogin(v.email, v.password);
        toast('Your account is ready.');
        navigate(next);
      });
    } catch (err) {
      if (err.status === 409) err.message = 'An account with this email already exists. Try logging in.';
      showFormError(form, err);
    }
  });
}

const settled = (p) => p.then((value) => ({ ok: true, value }), (error) => ({ ok: false, error }));

export async function dashboard({ el }) {
  const me = session.user();
  const has = (r) => session.hasRole(r);
  const [products, transfers, shop, pendingShops, users, audit] = await Promise.all([
    settled(get(`/products${qs({ size: 5, sort: 'createdAt,desc' })}`)),
    settled(get(`/ownership-transfers${qs({ size: 50, sort: 'createdAt,desc' })}`)),
    has('ADMIN') && !has('REPAIR_SHOP') ? Promise.resolve({ ok: false }) : settled(get('/repair-shops/me')),
    has('ADMIN') ? settled(get(`/admin/repair-shops${qs({ status: 'PENDING', size: 1 })}`)) : Promise.resolve({ ok: false }),
    has('ADMIN') ? settled(get(`/admin/users${qs({ size: 1 })}`)) : Promise.resolve({ ok: false }),
    has('ADMIN') ? settled(get(`/admin/audit-events${qs({ size: 6 })}`)) : Promise.resolve({ ok: false }),
  ]);

  const productPage = products.ok ? pageOf(products.value) : null;
  const transferList = transfers.ok ? pageOf(transfers.value).items : [];
  const incoming = transferList.filter((t) => t.toUser?.id === me.id && t.status === 'PENDING');
  const toComplete = transferList.filter((t) => t.fromUser?.id === me.id && t.status === 'ACCEPTED');
  const waiting = transferList.filter((t) => t.fromUser?.id === me.id && t.status === 'PENDING');
  const myShop = shop.ok ? shop.value : null;
  const pendingCount = pendingShops.ok ? pageOf(pendingShops.value).totalElements : 0;

  const todo = [];
  if (incoming.length) todo.push(html`<div class="notice">You have <b>${incoming.length}</b> ownership transfer${incoming.length > 1 ? 's' : ''} waiting for your answer. <a href="#/transfers">Review</a></div>`);
  if (toComplete.length) todo.push(html`<div class="notice ok">${toComplete.length} buyer${toComplete.length > 1 ? 's have' : ' has'} accepted your transfer. <a href="#/transfers">Complete it</a></div>`);
  if (myShop?.status === 'PENDING') todo.push(html`<div class="notice warn">Your repair shop application for <b>${myShop.name}</b> is waiting for an admin.</div>`);
  if (myShop?.status === 'REJECTED') todo.push(html`<div class="notice bad">Your repair shop application was rejected. <a href="#/shop">See details and apply again</a></div>`);
  if (has('ADMIN') && pendingCount) todo.push(html`<div class="notice warn"><b>${pendingCount}</b> repair shop application${pendingCount > 1 ? 's' : ''} to review. <a href="#/admin/shops">Review now</a></div>`);

  const hour = new Date().getHours();
  const greeting = hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening';

  render(el, html`
    <div class="stack">
      <div class="page-head">
        <div><h1>${greeting}, ${me.name.split(' ')[0]}</h1><div class="mt">${roleBadges(me.roles)}</div></div>
        <div class="actions">
          ${has('SELLER') ? html`<a class="btn" href="#/products/new">Register a product</a>` : ''}
          ${has('REPAIR_SHOP') ? html`<a class="btn" href="#/shop?tab=add">Add a service record</a>` : ''}
          <a class="btn secondary" href="#/passport">Check a passport</a>
        </div>
      </div>
      ${todo.length ? html`<div class="stack" style="gap:10px">${todo}</div>` : ''}
      <div class="grid grid-4">
        <div class="card stat"><span class="label">My products</span><span class="value">${productPage?.totalElements ?? '—'}</span><a href="#/products">View products</a></div>
        <div class="card stat"><span class="label">Open transfers</span><span class="value">${incoming.length + toComplete.length + waiting.length}</span><a href="#/transfers">View transfers</a></div>
        ${has('ADMIN')
          ? html`<div class="card stat"><span class="label">Shop applications</span><span class="value">${pendingCount}</span><a href="#/admin/shops">Review</a></div>
                 <div class="card stat"><span class="label">Users</span><span class="value">${users.ok ? pageOf(users.value).totalElements : '—'}</span><a href="#/admin/users">Manage users</a></div>`
          : html`<div class="card stat"><span class="label">Repair shop</span><span class="value" style="font-size:1.2rem">${myShop ? statusBadge(myShop.status) : 'Not a shop'}</span><a href="#/shop">${myShop ? 'Open workspace' : 'Apply to be a shop'}</a></div>`}
      </div>
      <div class="grid grid-2">
        <div class="card">
          <div class="card-head"><div><h2>Recent products</h2><p>Devices you own.</p></div><a href="#/products">All products</a></div>
          ${productPage?.items.length
            ? html`<div class="table-wrap"><table class="table"><tbody>${productPage.items.map((p) => html`
                <tr class="clickable" data-href="#/products/${p.id}"><td><b>${p.brand} ${p.model}</b><div class="small muted mono">${p.publicCode}</div></td>
                <td>${p.category?.name}</td><td>${statusBadge(p.status)}</td></tr>`)}</tbody></table></div>`
            : emptyState('No products yet', has('SELLER') ? 'Register your first device to create its passport.' : 'Devices transferred to you will appear here.',
              has('SELLER') ? html`<a class="btn" href="#/products/new">Register a product</a>` : '')}
        </div>
        ${has('ADMIN') && audit.ok
          ? html`<div class="card"><div class="card-head"><div><h2>Latest activity</h2><p>From the audit log.</p></div><a href="#/admin">Admin overview</a></div>
              <div class="table-wrap"><table class="table"><tbody>${pageOf(audit.value).items.map((a) => html`
                <tr><td><b>${titleCase(a.action)}</b><div class="small muted">${a.actorEmail || 'system'}</div></td><td class="small muted nowrap">${fmtDateTime(a.occurredAt)}</td></tr>`)}</tbody></table></div></div>`
          : html`<div class="card"><div class="card-head"><div><h2>Transfers</h2><p>Devices moving to or from you.</p></div><a href="#/transfers">All transfers</a></div>
              ${transferList.length
                ? html`<div class="table-wrap"><table class="table"><tbody>${transferList.slice(0, 5).map((t) => html`
                    <tr class="clickable" data-href="#/transfers"><td><b>Product #${t.productId}</b><div class="small muted">${t.fromUser?.name} → ${t.toUser?.name}</div></td>
                    <td>${statusBadge(t.status)}</td><td class="small muted nowrap">${fmtDate(t.createdAt)}</td></tr>`)}</tbody></table></div>`
                : emptyState('No transfers', 'When you sell or buy a device, the transfer shows here.')}</div>`}
      </div>
    </div>`);
  on(el, 'click', 'tr[data-href]', (e, row) => navigate(row.dataset.href));
}

const ROLE_HELP = {
  ADMIN: 'Approve repair shops, manage accounts and roles, read the audit log and see every product.',
  SELLER: 'Register products, add warranties, share full history and transfer ownership.',
  BUYER: 'Receive products by transfer and view full histories that owners share with you.',
  REPAIR_SHOP: 'Add, correct and void service records for any product by its code.',
};

export async function profile({ el }) {
  const me = await get('/auth/me');
  session.updateUser(me);
  render(el, html`
    <div class="stack" style="max-width:760px">
      <div class="page-head"><div><h1>Your profile</h1><p>Member since ${fmtDate(me.createdAt)}</p></div></div>
      <div class="card">
        <div class="card-head"><div><h2>Account</h2><p>${me.email}</p></div>${roleBadges(me.roles)}</div>
        <div class="card-body">
          <form class="form" data-form="name" novalidate>
            ${formError()}
            ${field('Full name', html`<input name="name" value="${me.name}" maxlength="100" required>`)}
            <div class="form-actions"><button class="btn" type="submit">Save name</button></div>
          </form>
        </div>
      </div>
      <div class="card">
        <div class="card-head"><div><h2>What your roles let you do</h2><p>An admin changes roles. The Repair shop role comes from an approved application.</p></div></div>
        <div class="card-body"><ul class="role-list">${me.roles.map((r) => html`<li>${roleBadges([r])}<span>${ROLE_HELP[r] || ''}</span></li>`)}</ul>
          ${me.roles.includes('REPAIR_SHOP') ? '' : html`<p class="small muted mt">Run a repair shop? <a href="#/shop">Apply to become one</a>.</p>`}</div>
      </div>
      <div class="card">
        <div class="card-head"><div><h2>Change password</h2><p>You stay logged in on this device.</p></div></div>
        <div class="card-body">
          <form class="form" data-form="password" novalidate>
            ${formError()}
            ${field('Current password', html`<input type="password" name="currentPassword" autocomplete="current-password" required>`)}
            <div class="form-grid">
              ${field('New password', html`<input type="password" name="newPassword" autocomplete="new-password" minlength="8" maxlength="72" required>`, 'At least 8 characters, one letter and one digit.')}
              ${field('Repeat new password', html`<input type="password" name="confirmPassword" autocomplete="new-password" maxlength="72" required>`)}
            </div>
            <label class="check"><input type="checkbox" data-show-passwords> Show passwords</label>
            <div class="form-actions"><button class="btn" type="submit">Change password</button></div>
          </form>
        </div>
      </div>
    </div>`);

  on(el, 'submit', '[data-form=name]', async (e, form) => {
    e.preventDefault();
    clearFormError(form);
    try {
      await busy(form.querySelector('[type=submit]'), async () => {
        const updated = await put('/auth/me', { name: form.name.value.trim() });
        session.updateUser(updated);
        toast('Your name was saved.');
        reload();
      });
    } catch (err) { showFormError(form, err); }
  });
  on(el, 'submit', '[data-form=password]', async (e, form) => {
    e.preventDefault();
    clearFormError(form);
    const v = values(form, { emptyAsNull: false });
    if (v.newPassword !== v.confirmPassword) {
      showFormError(form, { fieldErrors: { confirmPassword: 'Does not match the new password.' } });
      return;
    }
    if (v.newPassword && v.newPassword === v.currentPassword) {
      showFormError(form, { fieldErrors: { newPassword: 'Choose a password different from the current one.' } });
      return;
    }
    try {
      await busy(form.querySelector('[type=submit]'), async () => {
        await put('/auth/me', { name: me.name, currentPassword: v.currentPassword, newPassword: v.newPassword });
        form.reset();
        toast('Your password was changed.');
      });
    } catch (err) { showFormError(form, err); }
  });
  on(el, 'change', '[data-show-passwords]', (e, box) => {
    for (const input of el.querySelectorAll('[data-form=password] input[name$="assword"]')) input.type = box.checked ? 'text' : 'password';
  });
}
