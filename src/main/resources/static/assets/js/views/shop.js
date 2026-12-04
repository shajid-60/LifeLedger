// Repair shop workspace: apply, then (once approved) add service records, manage records, parts and the profile.
import { get, post, put, del, session, pageOf, qs, refreshUser } from '../api.js';
import {
  html, render, on, values, busy, showFormError, clearFormError, formError, field, toast, modal,
  fmtDateTime, statusBadge, badge, emptyState, pager, todayIso, titleCase,
} from '../ui.js';
import { navigate, reload } from '../nav.js';
import { serviceRecordRows } from './common.js';

const SERVICE_TYPES = ['REPAIR', 'MAINTENANCE', 'INSPECTION'];
const PART_KINDS = ['BATTERY', 'SCREEN', 'KEYBOARD', 'STORAGE', 'MEMORY', 'MOTHERBOARD', 'FAN', 'CHARGER', 'OTHER'];

// Part-line add/remove buttons work in page forms and in dialogs alike
document.addEventListener('click', (e) => {
  const add = e.target.closest('[data-part-add]');
  if (add) {
    const box = add.closest('[data-parts]');
    box.querySelector('[data-lines]').append(box.querySelector('template').content.cloneNode(true));
    return;
  }
  const remove = e.target.closest('[data-part-remove]');
  if (remove) remove.closest('.part-line').remove();
});

function partLine(catalogue, line = {}) {
  return html`<div class="part-line">
    <select data-part aria-label="Part"><option value="">Choose a part…</option>
      ${catalogue.map((p) => html`<option value="${p.id}" ${p.id === line.partId ? 'selected' : ''}>${p.name} (${p.partNumber})</option>`)}</select>
    <input type="number" data-qty min="1" max="1000" value="${line.quantity ?? 1}" aria-label="Quantity">
    <label class="check small"><input type="checkbox" data-genuine ${line.genuine === false ? '' : 'checked'}> Genuine</label>
    <button type="button" class="btn ghost sm" data-part-remove aria-label="Remove part">Remove</button>
  </div>`;
}

function partsEditor(catalogue, lines = []) {
  return html`<div class="field" data-parts>
    <span class="label">Parts used</span>
    <div class="stack" style="gap:8px" data-lines>${lines.map((l) => partLine(catalogue, l))}</div>
    <template>${partLine(catalogue)}</template>
    <div class="row"><button type="button" class="btn secondary sm" data-part-add>Add a part</button>
      ${catalogue.length ? '' : html`<span class="hint">The catalogue is empty. Add parts in the Parts tab first.</span>`}</div>
  </div>`;
}

function collectParts(form) {
  return [...form.querySelectorAll('[data-lines] .part-line')]
    .map((line) => ({
      partId: Number(line.querySelector('[data-part]').value),
      quantity: Number(line.querySelector('[data-qty]').value || 1),
      genuine: line.querySelector('[data-genuine]').checked,
    }))
    .filter((p) => p.partId);
}

function recordFields(r = {}) {
  return html`
    <div class="form-grid">
      ${field('Service date', html`<input type="date" name="serviceDate" value="${r.serviceDate || todayIso()}" max="${todayIso()}" required>`)}
      ${field('Type', html`<select name="serviceType">${SERVICE_TYPES.map((t) => html`<option value="${t}" ${t === r.serviceType ? 'selected' : ''}>${titleCase(t)}</option>`)}</select>`)}
      ${field('Cost (BDT)', html`<input type="number" name="cost" min="0" step="0.01" value="${r.cost ?? ''}" placeholder="4500.00">`, 'Optional')}
    </div>
    ${field('Work done', html`<textarea name="description" maxlength="2000" required placeholder="Replaced battery and cleaned fan">${r.description || ''}</textarea>`)}
    ${field('Evidence link', html`<input type="url" name="evidenceUrl" value="${r.evidenceUrl || ''}" maxlength="500" placeholder="https://… invoice or photo">`, 'Optional')}`;
}

function recordBody(v, form) {
  return {
    serviceDate: v.serviceDate,
    serviceType: v.serviceType,
    description: v.description,
    cost: v.cost === null ? null : Number(v.cost),
    evidenceUrl: v.evidenceUrl,
    parts: collectParts(form),
  };
}

async function loadParts() {
  return pageOf(await get(`/parts${qs({ size: 500, sort: 'name,asc' })}`)).items;
}

export async function workspace({ el, query }) {
  const rolesBefore = (session.user()?.roles || []).join();
  await refreshUser();
  if ((session.user()?.roles || []).join() !== rolesBefore) { reload(); return; }

  let shop = null;
  try {
    shop = await get('/repair-shops/me');
  } catch (err) {
    if (err.status !== 404) throw err;
  }

  if (!shop || shop.status === 'REJECTED') return applyPage(el, shop);
  if (shop.status !== 'APPROVED') {
    render(el, html`<div class="stack" style="max-width:720px">
      <div class="page-head"><div><h1>${shop.name}</h1><div class="mt">${statusBadge(shop.status)}</div></div></div>
      <div class="card card-body stack">
        ${shop.status === 'PENDING'
          ? html`<div class="notice warn">Your application is waiting for an admin to review it. You can add service records as soon as it is approved.</div>`
          : html`<div class="notice bad">This shop has been suspended by an admin, so it cannot add service records. Contact LifeLedger support.</div>`}
        ${shopFacts(shop)}
      </div></div>`);
    return;
  }
  return approvedWorkspace(el, shop, query);
}

function shopFacts(shop) {
  return html`<dl class="facts">
    <dt>Shop name</dt><dd>${shop.name}</dd>
    <dt>Address</dt><dd>${shop.address}</dd>
    <dt>Licence number</dt><dd class="mono">${shop.licenceNo}</dd>
    <dt>Applied</dt><dd>${fmtDateTime(shop.createdAt)}</dd>
    ${shop.approvedAt ? html`<dt>Approved</dt><dd>${fmtDateTime(shop.approvedAt)}</dd>` : ''}
  </dl>`;
}

function applyPage(el, rejected) {
  const canApply = session.hasRole('SELLER') || session.hasRole('BUYER');
  render(el, html`
    <div class="stack" style="max-width:720px">
      <div class="page-head"><div><h1>Become an approved repair shop</h1>
        <p>Approved shops add verified service records to device passports. An admin checks every application.</p></div></div>
      ${rejected ? html`<div class="notice bad">Your application for <b>${rejected.name}</b> was rejected${rejected.rejectionReason ? html`: ${rejected.rejectionReason}` : ''}. You can correct it and apply again.</div>` : ''}
      ${canApply
        ? html`<div class="card"><div class="card-body">
            <form class="form" data-form="apply" novalidate>
              ${formError()}
              ${field('Shop name', html`<input name="name" value="${rejected?.name || ''}" maxlength="150" required placeholder="FixIt Khulna">`)}
              ${field('Address', html`<input name="address" value="${rejected?.address || ''}" maxlength="255" required placeholder="12 KDA Avenue, Khulna">`)}
              ${field('Trade licence number', html`<input name="licenceNo" value="${rejected?.licenceNo || ''}" maxlength="50" required class="mono" placeholder="LIC-KHL-0001">`, 'Each licence can be registered once.')}
              <div class="form-actions"><button class="btn" type="submit">Send application</button></div>
            </form></div></div>`
        : html`<div class="card">${emptyState('Not available for admin accounts', 'Repair shops apply with a seller or buyer account.')}</div>`}
    </div>`);
  on(el, 'submit', '[data-form=apply]', async (e, form) => {
    e.preventDefault();
    clearFormError(form);
    try {
      await busy(form.querySelector('[type=submit]'), async () => {
        await post('/repair-shops', values(form));
        toast('Application sent. An admin will review it.');
        reload();
      });
    } catch (err) {
      if (err.status === 409) err.message = err.problem.detail || 'You already have a shop, or this licence number is taken.';
      showFormError(form, err);
    }
  });
}

async function approvedWorkspace(el, shop, query) {
  const TABS = [['add', 'Add a service record'], ['records', 'Our records'], ['parts', 'Parts catalogue'], ['profile', 'Shop profile']];
  let tab = query.get('tab') || 'add';
  if (!TABS.some(([t]) => t === tab)) tab = 'add';

  render(el, html`
    <div class="stack">
      <div class="page-head"><div><h1>${shop.name}</h1><p>${shop.address}</p></div><div class="actions">${statusBadge(shop.status)}</div></div>
      <div class="tabs" role="tablist">${TABS.map(([t, label]) => html`<button role="tab" data-tab="${t}" aria-selected="${t === tab}">${label}</button>`)}</div>
      <div data-pane></div>
    </div>`);
  const pane = el.querySelector('[data-pane]');
  on(el, 'click', '[data-tab]', (e, b) => navigate(`#/shop?tab=${b.dataset.tab}`));

  if (tab === 'add') return addRecordTab(pane, query.get('code'));
  if (tab === 'records') return recordsTab(pane, Number(query.get('page') || 0));
  if (tab === 'parts') return partsTab(pane, query);
  return profileTab(pane, shop);
}

async function addRecordTab(pane, code) {
  render(pane, html`
    <div class="grid grid-2" style="align-items:start">
      <div class="card"><div class="card-head"><div><h2>1. Find the device</h2><p>Scan its QR code or type the passport code.</p></div></div>
        <div class="card-body">
          <form class="lookup" data-form="find" style="margin:0">
            <input name="code" value="${code || ''}" placeholder="Passport code" aria-label="Passport code" required>
            <button class="btn lg" type="submit">Find</button>
          </form>
          <div data-device class="mt"></div>
        </div></div>
      <div class="card" data-step2><div class="card-head"><div><h2>2. Record the service</h2><p>Find the device first.</p></div></div></div>
    </div>`);

  const step2 = pane.querySelector('[data-step2]');
  const deviceBox = pane.querySelector('[data-device]');

  async function find(c) {
    deviceBox.innerHTML = '';
    let p;
    try {
      p = await get(`/passport/${encodeURIComponent(c.toUpperCase())}`);
    } catch (err) {
      render(deviceBox, html`<div class="notice bad">${err.status === 404 ? 'No device has this passport code.' : err.message}</div>`);
      return;
    }
    render(deviceBox, html`<div class="notice ok"><b>${p.brand} ${p.model}</b> · ${p.category?.name} · <span class="mono">${p.publicCode}</span>
      <div class="small">${p.verifiedServiceCount} verified service${p.verifiedServiceCount === 1 ? '' : 's'} so far</div></div>`);
    if (p.status !== 'ACTIVE') {
      render(step2, html`<div class="card-body"><div class="notice warn">This product is archived, so no new records can be added.</div></div>`);
      return;
    }
    const catalogue = await loadParts();
    render(step2, html`
      <div class="card-head"><div><h2>2. Record the service</h2><p>For ${p.brand} ${p.model} (${p.publicCode}). You can edit it for 24 hours.</p></div></div>
      <div class="card-body">
        <form class="form" data-form="record" novalidate>
          ${formError()}
          ${recordFields()}
          ${partsEditor(catalogue)}
          <div class="form-actions"><button class="btn" type="submit">Save service record</button></div>
        </form>
      </div>`);
    const form = step2.querySelector('form');
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      clearFormError(form);
      try {
        await busy(form.querySelector('[type=submit]'), async () => {
          await post(`/products/${p.productId}/service-records`, recordBody(values(form), form));
          toast('Service record saved. It now shows on the passport.');
          navigate('#/shop?tab=records');
        });
      } catch (err) { showFormError(form, err); }
    });
  }

  on(pane, 'submit', '[data-form=find]', (e, form) => {
    e.preventDefault();
    const c = form.code.value.trim();
    if (c) find(c);
  });
  if (code) find(code);
}

async function recordsTab(pane, page) {
  const data = pageOf(await get(`/service-records${qs({ page, size: 15, sort: 'serviceDate,desc' })}`));
  const now = Date.now();
  const editable = (r) => !r.voided && r.editableUntil && Date.parse(r.editableUntil) > now;
  render(pane, html`<div class="card">
    <div class="card-head"><div><h2>Our service records</h2><p>Editable for 24 hours after saving. After that, void a wrong record with a reason.</p></div>
      <a class="btn sm" href="#/shop?tab=add">Add a record</a></div>
    ${serviceRecordRows(data.items, {
      showProduct: true,
      actions: (r) => r.voided ? '' : html`<div class="actions">
        ${editable(r) ? html`<button class="btn secondary sm" data-edit="${r.id}" title="Until ${fmtDateTime(r.editableUntil)}">Edit</button>` : ''}
        <button class="btn danger-outline sm" data-void="${r.id}">Void</button></div>`,
    })}
    ${data.items.length ? pager(data, 'records') : ''}
  </div>`);

  on(pane, 'click', '[data-page]', (e, b) => navigate(`#/shop?tab=records&page=${b.dataset.page}`));
  on(pane, 'click', '[data-edit]', async (e, b) => {
    const r = data.items.find((x) => String(x.id) === b.dataset.edit);
    const catalogue = await loadParts();
    const saved = await modal({
      title: `Edit record for product #${r.productId}`, submitLabel: 'Save changes',
      body: html`${recordFields(r)}${partsEditor(catalogue, r.parts)}`,
      onSubmit: (v, form) => put(`/service-records/${r.id}`, recordBody(v, form)),
    });
    if (saved) { toast('Record updated.'); reload(); }
  });
  on(pane, 'click', '[data-void]', async (e, b) => {
    const r = await modal({
      title: 'Void this record', submitLabel: 'Void record', danger: true,
      body: html`<p class="muted">The record stays on the device's history, marked as voided, with your reason.</p>
        ${field('Reason', html`<input name="reason" required maxlength="500" placeholder="Entered on the wrong product">`)}`,
      onSubmit: (v) => del(`/service-records/${b.dataset.void}`, { reason: v.reason }),
    });
    if (r) { toast('Record voided.'); reload(); }
  });
}

async function partsTab(pane, query) {
  const search = query.get('search') || '';
  const page = Number(query.get('page') || 0);
  const data = pageOf(await get(`/parts${qs({ search, page, size: 20, sort: 'name,asc' })}`));
  render(pane, html`<div class="card">
    <div class="card-head"><div><h2>Parts catalogue</h2><p>Shared by all shops. Pick parts from here when you record a service.</p></div>
      <button class="btn sm" data-action="add-part">Add a part</button></div>
    <div class="card-body" style="padding-bottom:0">
      <form class="toolbar" data-form="search"><input type="search" name="search" value="${search}" placeholder="Search parts"><button class="btn secondary" type="submit">Search</button></form>
    </div>
    ${data.items.length
      ? html`<div class="table-wrap"><table class="table"><thead><tr><th>Name</th><th>Part number</th><th>Kind</th></tr></thead>
          <tbody>${data.items.map((p) => html`<tr><td><b>${p.name}</b></td><td class="mono">${p.partNumber}</td><td>${badge(titleCase(p.kind), 'neutral')}</td></tr>`)}</tbody></table></div>
        ${pager(data, 'parts')}`
      : emptyState('No parts found', 'Add the parts your shop uses.')}
  </div>`);
  on(pane, 'submit', '[data-form=search]', (e, form) => { e.preventDefault(); navigate(`#/shop${qs({ tab: 'parts', search: form.search.value.trim() })}`); });
  on(pane, 'click', '[data-page]', (e, b) => navigate(`#/shop${qs({ tab: 'parts', search, page: b.dataset.page })}`));
  on(pane, 'click', '[data-action=add-part]', async () => {
    const r = await modal({
      title: 'Add a part', submitLabel: 'Add part',
      body: html`
        ${field('Name', html`<input name="name" required maxlength="150" placeholder="Battery 56Wh">`)}
        <div class="form-grid">
          ${field('Part number', html`<input name="partNumber" required maxlength="100" class="mono" placeholder="BAT-56">`, 'Unique in the catalogue')}
          ${field('Kind', html`<input name="kind" required maxlength="50" list="part-kinds" placeholder="BATTERY">`)}
        </div>
        <datalist id="part-kinds">${PART_KINDS.map((k) => html`<option value="${k}">`)}</datalist>`,
      onSubmit: (v) => post('/parts', v),
    });
    if (r) { toast(`Added ${r.name}.`); reload(); }
  });
}

function profileTab(pane, shop) {
  render(pane, html`<div class="grid grid-2" style="align-items:start">
    <div class="card"><div class="card-head"><h2>Shop details</h2></div><div class="card-body">${shopFacts(shop)}</div></div>
    <div class="card"><div class="card-head"><div><h2>Edit profile</h2><p>The licence number cannot change.</p></div></div><div class="card-body">
      <form class="form" data-form="profile" novalidate>
        ${formError()}
        ${field('Shop name', html`<input name="name" value="${shop.name}" maxlength="150" required>`)}
        ${field('Address', html`<input name="address" value="${shop.address}" maxlength="255" required>`)}
        <div class="form-actions"><button class="btn" type="submit">Save</button></div>
      </form></div></div>
  </div>`);
  on(pane, 'submit', '[data-form=profile]', async (e, form) => {
    e.preventDefault();
    clearFormError(form);
    try {
      await busy(form.querySelector('[type=submit]'), async () => {
        await put(`/repair-shops/${shop.id}`, values(form));
        toast('Shop profile saved.');
        reload();
      });
    } catch (err) { showFormError(form, err); }
  });
}

