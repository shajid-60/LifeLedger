// Products: list, register, and the product page (QR, warranties, sharing, records, owners, transfer).
import { api, get, post, put, del, session, pageOf, qs } from '../api.js';
import {
  html, render, on, values, busy, showFormError, clearFormError, formError, field, toast, modal, confirmDialog,
  fmtDate, fmtDateTime, statusBadge, badge, passportLabelBadges, emptyState, pager, todayIso,
} from '../ui.js';
import { navigate, reload } from '../nav.js';
import { timelineList, warrantyRows, serviceRecordRows, ownershipRows } from './common.js';

let categoriesCache;
async function categories() {
  categoriesCache ??= await get('/categories');
  return categoriesCache;
}

export async function list({ el, query }) {
  const search = query.get('search') || '';
  const category = query.get('category') || '';
  const status = query.get('status') || '';
  const page = Number(query.get('page') || 0);
  const [cats, data] = await Promise.all([
    categories(),
    get(`/products${qs({ search, category, status, page, size: 10, sort: 'createdAt,desc' })}`).then(pageOf),
  ]);
  const isSeller = session.hasRole('SELLER');
  const filtered = Boolean(search || category || status);

  render(el, html`
    <div class="stack">
      <div class="page-head">
        <div><h1>My products</h1><p>Every device you own, with its passport.</p></div>
        ${isSeller ? html`<div class="actions"><a class="btn" href="#/products/new">Register a product</a></div>` : ''}
      </div>
      <div class="card">
        <div class="card-body" style="padding-bottom:0">
          <form class="toolbar" data-form="filter">
            <input type="search" name="search" value="${search}" placeholder="Brand, model, serial or code">
            <select name="category" aria-label="Category"><option value="">All categories</option>
              ${cats.map((c) => html`<option value="${c.code}" ${c.code === category ? 'selected' : ''}>${c.name}</option>`)}</select>
            <select name="status" aria-label="Status"><option value="">Any status</option>
              ${['ACTIVE', 'ARCHIVED'].map((s) => html`<option value="${s}" ${s === status ? 'selected' : ''}>${s === 'ACTIVE' ? 'Active' : 'Archived'}</option>`)}</select>
            <button class="btn secondary" type="submit">Filter</button>
            ${filtered ? html`<a class="btn ghost" href="#/products">Clear</a>` : ''}
          </form>
        </div>
        ${data.items.length
          ? html`<div class="table-wrap"><table class="table">
              <thead><tr><th>Device</th><th>Category</th><th>Serial number</th><th>Purchased</th><th>Status</th></tr></thead>
              <tbody>${data.items.map((p) => html`<tr class="clickable" data-href="#/products/${p.id}">
                <td><b>${p.brand} ${p.model}</b><div class="small muted mono">${p.publicCode}</div></td>
                <td>${p.category?.name}</td>
                <td class="mono small">${p.serialNumber}</td>
                <td class="nowrap">${fmtDate(p.purchaseDate)}</td>
                <td>${statusBadge(p.status)}</td></tr>`)}</tbody></table></div>
            ${pager(data, 'products')}`
          : emptyState(filtered ? 'No product matches these filters' : 'No products yet',
              filtered ? 'Try a different search.' : isSeller ? 'Register your first device to create its passport and QR code.' : 'Devices transferred to you will appear here.',
              !filtered && isSeller ? html`<a class="btn" href="#/products/new">Register a product</a>` : '')}
      </div>
    </div>`);

  on(el, 'submit', '[data-form=filter]', (e, form) => {
    e.preventDefault();
    const v = values(form, { emptyAsNull: false });
    navigate(`#/products${qs(v)}`);
  });
  on(el, 'click', 'tr[data-href]', (e, row) => navigate(row.dataset.href));
  on(el, 'click', '[data-page]', (e, b) => navigate(`#/products${qs({ search, category, status, page: b.dataset.page })}`));
}

function productFields(p = {}, { withCategory = false, cats = [] } = {}) {
  return html`
    ${withCategory ? field('Category', html`<select name="categoryCode" required>
      ${cats.map((c) => html`<option value="${c.code}" ${c.code === 'LAPTOP' ? 'selected' : ''}>${c.name}</option>`)}</select>`, 'Each category checks its own serial-number and date rules.') : ''}
    <div class="form-grid">
      ${field('Brand', html`<input name="brand" value="${p.brand || ''}" maxlength="100" required placeholder="Dell">`)}
      ${field('Model', html`<input name="model" value="${p.model || ''}" maxlength="100" required placeholder="XPS 13 9340">`)}
    </div>
    <div class="form-grid">
      ${field('Serial number', html`<input name="serialNumber" value="${p.serialNumber || ''}" maxlength="100" required class="mono" placeholder="CN0XPS13-2026-1001">`)}
      ${field('Purchase date', html`<input type="date" name="purchaseDate" value="${p.purchaseDate || ''}" max="${todayIso()}">`, 'Optional')}
    </div>`;
}

export async function create({ el }) {
  const cats = await categories();
  render(el, html`
    <div class="stack" style="max-width:720px">
      <div class="page-head"><div><div class="crumbs"><a href="#/products">Products</a> / New</div>
        <h1>Register a product</h1><p>This creates the device's passport and QR code. You become its owner.</p></div></div>
      <div class="card"><div class="card-body">
        <form class="form" data-form="create" novalidate>
          ${formError()}
          ${productFields({}, { withCategory: true, cats })}
          <div class="form-actions"><button class="btn" type="submit">Register product</button><a class="btn ghost" href="#/products">Cancel</a></div>
        </form>
      </div></div>
    </div>`);
  on(el, 'submit', '[data-form=create]', async (e, form) => {
    e.preventDefault();
    clearFormError(form);
    try {
      await busy(form.querySelector('[type=submit]'), async () => {
        const created = await post('/products', values(form));
        toast(`Registered. Passport code ${created.publicCode}.`);
        navigate(`#/products/${created.id}`);
      });
    } catch (err) { showFormError(form, err); }
  });
}

const settled = (p) => p.then((value) => ({ ok: true, value }), () => ({ ok: false, value: null }));

export async function detail({ el, params, query }) {
  const id = Number(params.id);
  const me = session.user();
  const product = await get(`/products/${id}`);
  const isOwner = product.ownerId === me.id;
  const isAdmin = session.hasRole('ADMIN');
  const active = product.status === 'ACTIVE';

  const [warranties, grants, records, owners, timeline, transfers, passport] = await Promise.all([
    settled(get(`/products/${id}/warranties`)),
    isOwner ? settled(get(`/products/${id}/access-grants`)) : Promise.resolve({ ok: false }),
    settled(get(`/products/${id}/service-records${qs({ size: 100 })}`).then(pageOf)),
    settled(get(`/products/${id}/ownership-history`)),
    settled(get(`/products/${id}/timeline`)),
    isOwner ? settled(get(`/ownership-transfers${qs({ direction: 'outgoing', size: 100 })}`).then(pageOf)) : Promise.resolve({ ok: false }),
    settled(get(`/passport/${product.publicCode}`)),
  ]);
  const wList = warranties.ok ? (Array.isArray(warranties.value) ? warranties.value : pageOf(warranties.value).items) : [];
  const gList = grants.ok ? (Array.isArray(grants.value) ? grants.value : pageOf(grants.value).items) : [];
  const rList = records.ok ? records.value.items : [];
  const openTransfer = transfers.ok
    ? transfers.value.items.find((t) => t.productId === id && ['PENDING', 'ACCEPTED'].includes(t.status)) : null;
  const passportUrl = `${location.origin}/passport/${product.publicCode}`;

  const tabs = [
    ['overview', 'Overview'],
    ['timeline', 'Timeline'],
    ['records', 'Service records', rList.length],
    ['warranties', 'Warranties', wList.length],
    ...(isOwner ? [['sharing', 'Sharing', gList.filter((g) => g.status === 'ACTIVE').length]] : []),
    ['owners', 'Owners'],
  ];
  let tab = query.get('tab') || 'overview';
  if (!tabs.some(([t]) => t === tab)) tab = 'overview';

  render(el, html`
    <div class="stack">
      <div class="page-head">
        <div>
          <div class="crumbs"><a href="#/products">Products</a> / ${product.publicCode}</div>
          <h1>${product.brand} ${product.model}</h1>
          <div class="row mt">${statusBadge(product.status)} ${badge(product.category?.name, 'brand')}
            ${passport.ok ? passportLabelBadges(passport.value.labels) : ''}</div>
        </div>
        <div class="actions">
          ${isOwner && active ? html`<button class="btn secondary" data-action="edit">Edit</button>` : ''}
          ${isOwner && active && session.hasRole('SELLER') && !openTransfer ? html`<button class="btn" data-action="transfer">Transfer ownership</button>` : ''}
          <a class="btn secondary" href="#/passport/${product.publicCode}">Public passport</a>
          ${isOwner && active ? html`<button class="btn danger-outline" data-action="delete">Delete</button>` : ''}
        </div>
      </div>

      ${!isOwner && isAdmin ? html`<div class="notice">You are viewing this product as an admin. Only the owner can change it.</div>` : ''}
      ${openTransfer ? html`<div class="notice ${openTransfer.status === 'ACCEPTED' ? 'ok' : 'warn'} row" style="justify-content:space-between">
          <span>${openTransfer.status === 'ACCEPTED'
            ? html`<b>${openTransfer.toUser?.name}</b> accepted the transfer. Complete it to hand the device over.`
            : html`Transfer to <b>${openTransfer.toUser?.name}</b> is waiting for them to accept.`}</span>
          <span class="row">
            ${openTransfer.status === 'ACCEPTED' ? html`<button class="btn sm" data-transfer="complete" data-id="${openTransfer.id}">Complete transfer</button>` : ''}
            <button class="btn secondary sm" data-transfer="cancel" data-id="${openTransfer.id}">Cancel transfer</button>
          </span></div>` : ''}

      <div class="tabs" role="tablist">${tabs.map(([t, label, count]) => html`
        <button role="tab" type="button" data-tab="${t}" aria-selected="${t === tab}">${label}${count !== undefined ? html`<span class="count">${count}</span>` : ''}</button>`)}</div>

      <section data-pane="overview" ${tab !== 'overview' ? 'hidden' : ''}>
        <div class="grid grid-2">
          <div class="card"><div class="card-head"><h2>Details</h2></div><div class="card-body">
            <dl class="facts">
              <dt>Passport code</dt><dd class="mono">${product.publicCode}</dd>
              <dt>Serial number</dt><dd class="mono">${product.serialNumber}</dd>
              <dt>Category</dt><dd>${product.category?.name}</dd>
              <dt>Brand and model</dt><dd>${product.brand} ${product.model}</dd>
              <dt>Purchase date</dt><dd>${fmtDate(product.purchaseDate)}</dd>
              <dt>Registered</dt><dd>${fmtDateTime(product.createdAt)}</dd>
              <dt>Last changed</dt><dd>${fmtDateTime(product.updatedAt)}</dd>
            </dl></div></div>
          <div class="card"><div class="card-head"><div><h2>QR code</h2><p>Stick it on the device. Scanning it opens the public passport.</p></div></div>
            <div class="card-body stack">
              <div class="qr-box">
                ${isOwner ? html`<div class="qr-placeholder" data-qr>Loading…</div>` : html`<div class="qr-placeholder">Owner only</div>`}
                <div class="stack" style="gap:10px">
                  <div class="small muted">Passport link</div>
                  <a class="mono small" href="${passportUrl}" style="overflow-wrap:anywhere">${passportUrl}</a>
                  <div class="row">
                    ${isOwner ? html`<a class="btn sm" data-download href="#" download="lifeledger-${product.publicCode}.png" hidden>Download PNG</a>` : ''}
                    <button class="btn secondary sm" data-action="copy">Copy link</button>
                  </div>
                </div>
              </div>
            </div></div>
        </div>
      </section>

      <section data-pane="timeline" ${tab !== 'timeline' ? 'hidden' : ''}>
        <div class="card card-body">${timeline.ok ? timelineList(timeline.value) : emptyState('Timeline unavailable', '')}</div>
      </section>

      <section data-pane="records" ${tab !== 'records' ? 'hidden' : ''}>
        <div class="card">
          <div class="card-head"><div><h2>Service records</h2><p>Added by approved repair shops. Records are never deleted; mistakes are voided with a reason.</p></div></div>
          ${serviceRecordRows(rList, isAdmin ? { actions: (r) => r.voided ? '' : html`<div class="actions"><button class="btn danger-outline sm" data-void="${r.id}">Void</button></div>` } : {})}
        </div>
      </section>

      <section data-pane="warranties" ${tab !== 'warranties' ? 'hidden' : ''}>
        <div class="card">
          <div class="card-head"><div><h2>Warranties</h2><p>Shown on the passport as "Under warranty" while one covers today.</p></div>
            ${isOwner && active ? html`<button class="btn sm" data-action="add-warranty">Add warranty</button>` : ''}</div>
          ${warrantyRows(wList, isOwner && active ? { actions: (w) => html`<div class="actions">
              <button class="btn secondary sm" data-warranty-edit="${w.id}">Edit</button>
              <button class="btn danger-outline sm" data-warranty-delete="${w.id}">Delete</button></div>` } : {})}
        </div>
      </section>

      ${isOwner ? html`<section data-pane="sharing" ${tab !== 'sharing' ? 'hidden' : ''}>
        <div class="card">
          <div class="card-head"><div><h2>Shared full history</h2><p>Let a buyer see serial number, repairs, parts and owners before they buy. Access ends automatically.</p></div>
            ${active ? html`<button class="btn sm" data-action="add-grant">Share with a buyer</button>` : ''}</div>
          ${gList.length
            ? html`<div class="table-wrap"><table class="table">
                <thead><tr><th>Buyer</th><th>Shared</th><th>Until</th><th>Status</th><th></th></tr></thead>
                <tbody>${gList.map((g) => html`<tr>
                  <td><b>${g.grantee?.name}</b><div class="small muted">${g.grantee?.email}</div></td>
                  <td class="nowrap">${fmtDate(g.createdAt)}</td>
                  <td class="nowrap">${fmtDate(g.expiresAt)}</td>
                  <td>${statusBadge(g.status)}</td>
                  <td>${g.status === 'ACTIVE' ? html`<div class="actions"><button class="btn danger-outline sm" data-revoke="${g.id}">Revoke</button></div>` : ''}</td>
                </tr>`)}</tbody></table></div>`
            : emptyState('Not shared with anyone', 'Share the full history with a buyer by their account email.')}
        </div>
      </section>` : ''}

      <section data-pane="owners" ${tab !== 'owners' ? 'hidden' : ''}>
        <div class="card"><div class="card-head"><div><h2>Ownership history</h2><p>Every owner since the device was registered.</p></div></div>
          ${owners.ok ? ownershipRows(owners.value) : emptyState('History unavailable', '')}</div>
      </section>
    </div>`);

  // QR image needs the login token, so it is fetched as a blob
  if (isOwner) {
    api('GET', `/products/${id}/qr${qs({ size: 320 })}`, undefined, { asBlob: true }).then((blob) => {
      const url = URL.createObjectURL(blob);
      const box = el.querySelector('[data-qr]');
      if (box) box.outerHTML = `<img src="${url}" alt="QR code for passport ${product.publicCode}">`;
      const dl = el.querySelector('[data-download]');
      if (dl) { dl.href = url; dl.hidden = false; }
    }).catch(() => {
      const box = el.querySelector('[data-qr]');
      if (box) box.textContent = 'QR unavailable';
    });
  }

  on(el, 'click', '[data-tab]', (e, b) => {
    const t = b.dataset.tab;
    el.querySelectorAll('[data-tab]').forEach((x) => x.setAttribute('aria-selected', String(x === b)));
    el.querySelectorAll('[data-pane]').forEach((p) => { p.hidden = p.dataset.pane !== t; });
    window.history.replaceState(null, '', `#/products/${id}?tab=${t}`);
  });

  on(el, 'click', '[data-action=copy]', async () => {
    try { await navigator.clipboard.writeText(passportUrl); toast('Passport link copied.'); } catch { prompt('Copy this link:', passportUrl); }
  });

  on(el, 'click', '[data-action=edit]', async () => {
    const saved = await modal({
      title: 'Edit product', submitLabel: 'Save changes',
      body: productFields(product),
      onSubmit: (v) => put(`/products/${id}`, v),
    });
    if (saved) { toast('Product updated.'); reload(); }
  });

  on(el, 'click', '[data-action=delete]', async () => {
    const ok = await confirmDialog('Delete this product?',
      'A product with no history is deleted. A product with service records, warranties or past owners is archived instead, so its history is kept.',
      { confirmLabel: 'Delete', danger: true, onConfirm: () => del(`/products/${id}`) });
    if (ok) { toast('Done. Products with history are archived, not deleted.'); navigate('#/products'); }
  });

  on(el, 'click', '[data-action=transfer]', async () => {
    const created = await modal({
      title: 'Transfer ownership', submitLabel: 'Start transfer',
      body: html`<p class="muted">The buyer gets the request and must accept it. Then you complete the transfer and the device becomes theirs. Shared access is revoked when it completes.</p>
        ${field('Buyer\'s account email', html`<input type="email" name="recipientEmail" required placeholder="buyer@example.com">`)}`,
      onSubmit: (v) => post('/ownership-transfers', { productId: id, recipientEmail: v.recipientEmail }),
    });
    if (created) { toast('Transfer started. Waiting for the buyer to accept.'); reload(); }
  });

  on(el, 'click', '[data-transfer]', async (e, b) => {
    const action = b.dataset.transfer;
    const ok = await confirmDialog(
      action === 'complete' ? 'Complete the transfer?' : 'Cancel the transfer?',
      action === 'complete'
        ? 'The buyer becomes the owner straight away and your access to this product ends. This cannot be undone.'
        : 'The buyer will no longer be able to accept it.',
      { confirmLabel: action === 'complete' ? 'Complete transfer' : 'Cancel transfer', danger: action === 'cancel',
        onConfirm: () => post(`/ownership-transfers/${b.dataset.id}/${action}`) });
    if (!ok) return;
    if (action === 'complete') { toast('Transfer complete. The device has a new owner.'); navigate('#/transfers'); }
    else { toast('Transfer cancelled.'); reload(); }
  });

  const warrantyForm = (w = {}) => html`
    ${field('Provider', html`<input name="provider" value="${w.provider || ''}" maxlength="150" required placeholder="Dell Premium Care">`)}
    <div class="form-grid">
      ${field('Start date', html`<input type="date" name="startDate" value="${w.startDate || ''}" required>`)}
      ${field('End date', html`<input type="date" name="endDate" value="${w.endDate || ''}" required>`)}
    </div>
    ${field('Terms', html`<textarea name="terms" maxlength="1000" placeholder="Parts and labour">${w.terms || ''}</textarea>`, 'Optional')}`;

  on(el, 'click', '[data-action=add-warranty]', async () => {
    const r = await modal({ title: 'Add a warranty', submitLabel: 'Add warranty', body: warrantyForm(),
      onSubmit: (v) => post(`/products/${id}/warranties`, v) });
    if (r) { toast('Warranty added.'); navigateTab('warranties'); }
  });
  on(el, 'click', '[data-warranty-edit]', async (e, b) => {
    const w = wList.find((x) => String(x.id) === b.dataset.warrantyEdit);
    const r = await modal({ title: 'Edit warranty', body: warrantyForm(w),
      onSubmit: (v) => put(`/products/${id}/warranties/${w.id}`, v) });
    if (r) { toast('Warranty updated.'); navigateTab('warranties'); }
  });
  on(el, 'click', '[data-warranty-delete]', async (e, b) => {
    const ok = await confirmDialog('Delete this warranty?', 'It will no longer appear on the passport.',
      { confirmLabel: 'Delete', danger: true, onConfirm: () => del(`/products/${id}/warranties/${b.dataset.warrantyDelete}`) });
    if (ok) { toast('Warranty deleted.'); navigateTab('warranties'); }
  });

  on(el, 'click', '[data-action=add-grant]', async () => {
    const r = await modal({
      title: 'Share the full history', submitLabel: 'Share',
      body: html`<p class="muted">The buyer must have a LifeLedger buyer account. They will see the serial number, all repairs, warranties and owners.</p>
        ${field('Buyer\'s account email', html`<input type="email" name="granteeEmail" required placeholder="buyer@example.com">`)}
        ${field('Access until', html`<input type="date" name="until" min="${todayIso()}">`, 'Optional. 30 days if empty, at most one year.')}`,
      onSubmit: (v) => post(`/products/${id}/access-grants`, {
        granteeEmail: v.granteeEmail, expiresAt: v.until ? `${v.until}T23:59:59Z` : null,
      }),
    });
    if (r) { toast(`Shared with ${r.grantee?.name || 'the buyer'}.`); navigateTab('sharing'); }
  });
  on(el, 'click', '[data-revoke]', async (e, b) => {
    const ok = await confirmDialog('Revoke access?', 'The buyer will no longer see the full history.',
      { confirmLabel: 'Revoke', danger: true, onConfirm: () => del(`/products/${id}/access-grants/${b.dataset.revoke}`) });
    if (ok) { toast('Access revoked.'); navigateTab('sharing'); }
  });

  on(el, 'click', '[data-void]', async (e, b) => {
    const r = await modal({
      title: 'Void this service record', submitLabel: 'Void record', danger: true,
      body: html`<p class="muted">The record stays visible, marked as voided, with your reason.</p>
        ${field('Reason', html`<input name="reason" required maxlength="500" placeholder="Entered on the wrong product">`)}`,
      onSubmit: (v) => del(`/service-records/${b.dataset.void}`, { reason: v.reason }),
    });
    if (r) { toast('Record voided.'); navigateTab('records'); }
  });

  function navigateTab(t) {
    navigate(`#/products/${id}?tab=${t}`);
  }
}
