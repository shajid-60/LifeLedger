// Admin: repair shop applications, user accounts and the audit log.
import { get, post, put, patch, del, session, pageOf, qs } from '../api.js';
import {
  html, render, on, values, toast, modal, confirmDialog, field, fmtDate, fmtDateTime, statusBadge, roleBadges,
  badge, emptyState, pager, titleCase, ROLE_LABELS,
} from '../ui.js';
import { navigate, reload } from '../nav.js';

const SHOP_STATUSES = ['PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED'];

export async function shops({ el, query }) {
  const status = SHOP_STATUSES.includes(query.get('status')) ? query.get('status') : 'PENDING';
  const page = Number(query.get('page') || 0);
  const data = pageOf(await get(`/admin/repair-shops${qs({ status, page, size: 15, sort: 'createdAt,desc' })}`));

  render(el, html`
    <div class="stack">
      <div class="page-head"><div><h1>Repair shop applications</h1>
        <p>Approving a shop gives its manager the Repair shop role, so they can add service records.</p></div></div>
      <div class="tabs" role="tablist">${SHOP_STATUSES.map((s) => html`<button role="tab" data-status="${s}" aria-selected="${s === status}">${titleCase(s)}</button>`)}</div>
      <div class="card">
        ${data.items.length
          ? html`<div class="table-wrap"><table class="table">
              <thead><tr><th>Shop</th><th>Licence</th><th>Manager</th><th>Applied</th><th>Status</th><th></th></tr></thead>
              <tbody>${data.items.map((s) => html`<tr>
                <td><b>${s.name}</b><div class="small muted">${s.address}</div></td>
                <td class="mono small">${s.licenceNo}</td>
                <td class="small">User #${s.managerId}</td>
                <td class="nowrap small">${fmtDateTime(s.createdAt)}</td>
                <td>${statusBadge(s.status)}${s.approvedAt ? html`<div class="small muted">since ${fmtDate(s.approvedAt)}</div>` : ''}</td>
                <td><div class="actions">
                  ${s.status === 'PENDING' ? html`
                    <button class="btn sm" data-approve="${s.id}" data-name="${s.name}">Approve</button>
                    <button class="btn danger-outline sm" data-reject="${s.id}" data-name="${s.name}">Reject</button>` : ''}
                  ${s.status === 'APPROVED' ? html`<button class="btn danger-outline sm" data-suspend="${s.id}" data-name="${s.name}">Suspend</button>` : ''}
                </div></td>
              </tr>`)}</tbody></table></div>
            ${pager(data, 'shops')}`
          : emptyState(`No ${status.toLowerCase()} shops`, status === 'PENDING' ? 'New applications will appear here.' : '')}
      </div>
    </div>`);

  on(el, 'click', '[data-status]', (e, b) => navigate(`#/admin/shops?status=${b.dataset.status}`));
  on(el, 'click', '[data-page]', (e, b) => navigate(`#/admin/shops${qs({ status, page: b.dataset.page })}`));
  on(el, 'click', '[data-approve]', async (e, b) => {
    const ok = await confirmDialog(`Approve ${b.dataset.name}?`, 'The manager gets the Repair shop role and can add service records straight away.',
      { confirmLabel: 'Approve', onConfirm: () => post(`/admin/repair-shops/${b.dataset.approve}/approve`) });
    if (ok) { toast(`${b.dataset.name} approved.`); reload(); }
  });
  on(el, 'click', '[data-reject]', async (e, b) => {
    const r = await modal({
      title: `Reject ${b.dataset.name}?`, submitLabel: 'Reject', danger: true,
      body: html`<p class="muted">The applicant can correct the application and apply again.</p>
        ${field('Reason', html`<textarea name="reason" maxlength="500" placeholder="Licence number could not be verified"></textarea>`, 'Optional, shown to the applicant')}`,
      onSubmit: (v) => post(`/admin/repair-shops/${b.dataset.reject}/reject`, { reason: v.reason }),
    });
    if (r) { toast('Application rejected.'); reload(); }
  });
  on(el, 'click', '[data-suspend]', async (e, b) => {
    const ok = await confirmDialog(`Suspend ${b.dataset.name}?`, 'The shop disappears from the directory and its manager loses the Repair shop role. Its past records stay.',
      { confirmLabel: 'Suspend', danger: true, onConfirm: () => del(`/repair-shops/${b.dataset.suspend}`) });
    if (ok) { toast('Shop suspended.'); reload(); }
  });
}

export async function users({ el, query }) {
  const search = query.get('search') || '';
  const role = query.get('role') || '';
  const enabled = query.get('enabled') || '';
  const page = Number(query.get('page') || 0);
  const data = pageOf(await get(`/admin/users${qs({ search, role, enabled, page, size: 20, sort: 'createdAt,desc' })}`));
  const me = session.user();

  render(el, html`
    <div class="stack">
      <div class="page-head"><div><h1>Users</h1><p>Disable an account to block its logins, or change which roles it has.</p></div></div>
      <div class="card">
        <div class="card-body" style="padding-bottom:0">
          <form class="toolbar" data-form="filter">
            <input type="search" name="search" value="${search}" placeholder="Name or email">
            <select name="role" aria-label="Role"><option value="">All roles</option>
              ${Object.entries(ROLE_LABELS).map(([k, v]) => html`<option value="${k}" ${k === role ? 'selected' : ''}>${v}</option>`)}</select>
            <select name="enabled" aria-label="Status"><option value="">Any status</option>
              <option value="true" ${enabled === 'true' ? 'selected' : ''}>Enabled</option>
              <option value="false" ${enabled === 'false' ? 'selected' : ''}>Disabled</option></select>
            <button class="btn secondary" type="submit">Filter</button>
          </form>
        </div>
        ${data.items.length
          ? html`<div class="table-wrap"><table class="table">
              <thead><tr><th>User</th><th>Roles</th><th>Joined</th><th>Status</th><th></th></tr></thead>
              <tbody>${data.items.map((u) => html`<tr>
                <td><b>${u.name}</b>${u.id === me.id ? ' (you)' : ''}<div class="small muted">${u.email}</div></td>
                <td>${roleBadges(u.roles)}</td>
                <td class="nowrap small">${fmtDate(u.createdAt)}</td>
                <td>${u.enabled ? badge('Enabled', 'ok') : badge('Disabled', 'bad')}</td>
                <td><div class="actions">
                  <button class="btn secondary sm" data-roles="${u.id}">Roles</button>
                  ${u.id === me.id ? '' : u.enabled
                    ? html`<button class="btn danger-outline sm" data-disable="${u.id}">Disable</button>`
                    : html`<button class="btn sm" data-enable="${u.id}">Enable</button>`}
                </div></td>
              </tr>`)}</tbody></table></div>
            ${pager(data, 'users')}`
          : emptyState('No users match', 'Try another search.')}
      </div>
    </div>`);

  const find = (id) => data.items.find((u) => String(u.id) === id);
  on(el, 'submit', '[data-form=filter]', (e, form) => { e.preventDefault(); navigate(`#/admin/users${qs(values(form, { emptyAsNull: false }))}`); });
  on(el, 'click', '[data-page]', (e, b) => navigate(`#/admin/users${qs({ search, role, enabled, page: b.dataset.page })}`));
  on(el, 'click', '[data-disable]', async (e, b) => {
    const u = find(b.dataset.disable);
    const ok = await confirmDialog(`Disable ${u.name}?`, 'They will not be able to log in until an admin enables the account again.',
      { confirmLabel: 'Disable', danger: true, onConfirm: () => patch(`/admin/users/${u.id}/status`, { enabled: false }) });
    if (ok) { toast(`${u.name} disabled.`); reload(); }
  });
  on(el, 'click', '[data-enable]', async (e, b) => {
    const u = find(b.dataset.enable);
    await patch(`/admin/users/${u.id}/status`, { enabled: true }).then(() => { toast(`${u.name} enabled.`); reload(); },
      (err) => toast(err.message, 'bad'));
  });
  on(el, 'click', '[data-roles]', async (e, b) => {
    const u = find(b.dataset.roles);
    const r = await modal({
      title: `Roles for ${u.name}`, submitLabel: 'Save roles',
      body: html`<div class="stack" style="gap:10px">
        ${['ADMIN', 'SELLER', 'BUYER'].map((role) => html`<label class="check"><input type="checkbox" name="${role}" ${u.roles.includes(role) ? 'checked' : ''}> ${ROLE_LABELS[role]}</label>`)}
        <p class="muted small">The Repair shop role comes only from approving a shop, so it is kept as it is.${u.id === me.id ? ' You cannot remove your own admin role.' : ''}</p></div>`,
      onSubmit: (v) => put(`/admin/users/${u.id}/roles`, { roles: ['ADMIN', 'SELLER', 'BUYER'].filter((x) => v[x]) }),
    });
    if (r) { toast('Roles saved.'); reload(); }
  });
}

const ENTITY_TYPES = ['User', 'Product', 'Warranty', 'ProductAccessGrant', 'RepairShop', 'ServiceRecord', 'OwnershipTransfer', 'Part'];

function entityLink(a) {
  if (a.entityType === 'Product' && a.entityId) return html`<a href="#/products/${a.entityId}">Product #${a.entityId}</a>`;
  return a.entityType ? `${a.entityType}${a.entityId ? ` #${a.entityId}` : ''}` : '—';
}

function details(d) {
  if (!d || !Object.keys(d).length) return '';
  return Object.entries(d).map(([k, v]) => `${k}: ${typeof v === 'object' ? JSON.stringify(v) : v}`).join(' · ');
}

export async function audit({ el, query }) {
  const action = query.get('action') || '';
  const entityType = query.get('entityType') || '';
  const from = query.get('from') || '';
  const to = query.get('to') || '';
  const page = Number(query.get('page') || 0);
  const data = pageOf(await get(`/admin/audit-events${qs({
    action, entityType, page, size: 25,
    from: from ? `${from}T00:00:00Z` : '', to: to ? `${to}T23:59:59Z` : '',
  })}`));

  render(el, html`
    <div class="stack">
      <div class="page-head"><div><h1>Audit log</h1><p>Every important change, who made it and when. Entries are written after the change is saved.</p></div></div>
      <div class="card">
        <div class="card-body" style="padding-bottom:0">
          <form class="toolbar" data-form="filter">
            <input name="action" value="${action}" placeholder="Action, e.g. PRODUCT_REGISTERED" style="max-width:260px">
            <select name="entityType" aria-label="Entity"><option value="">All entities</option>
              ${ENTITY_TYPES.map((t) => html`<option value="${t}" ${t === entityType ? 'selected' : ''}>${t}</option>`)}</select>
            <input type="date" name="from" value="${from}" aria-label="From" style="width:auto">
            <input type="date" name="to" value="${to}" aria-label="To" style="width:auto">
            <button class="btn secondary" type="submit">Filter</button>
            ${action || entityType || from || to ? html`<a class="btn ghost" href="#/admin/audit">Clear</a>` : ''}
          </form>
        </div>
        ${data.items.length
          ? html`<div class="table-wrap"><table class="table">
              <thead><tr><th>When</th><th>Who</th><th>Action</th><th>On</th><th>Details</th></tr></thead>
              <tbody>${data.items.map((a) => html`<tr>
                <td class="nowrap small">${fmtDateTime(a.occurredAt)}</td>
                <td class="small">${a.actorEmail || 'system'}</td>
                <td>${badge(titleCase(a.action), a.action.includes('DELETED') || a.action.includes('VOIDED') || a.action.includes('DISABLED') || a.action.includes('REJECTED') || a.action.includes('SUSPENDED') ? 'bad' : 'brand')}</td>
                <td class="small nowrap">${entityLink(a)}</td>
                <td><div class="json">${details(a.details)}</div></td>
              </tr>`)}</tbody></table></div>
            ${pager(data, 'events')}`
          : emptyState('No events match', 'Try different filters.')}
      </div>
    </div>`);

  on(el, 'submit', '[data-form=filter]', (e, form) => {
    e.preventDefault();
    const v = values(form, { emptyAsNull: false });
    v.action = v.action.toUpperCase();
    navigate(`#/admin/audit${qs(v)}`);
  });
  on(el, 'click', '[data-page]', (e, b) => navigate(`#/admin/audit${qs({ action, entityType, from, to, page: b.dataset.page })}`));
}
