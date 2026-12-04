// Rendering helpers: escaped HTML templates, formatting, dialogs, toasts and form errors.

/** HTML that is already safe and must not be escaped again. */
export class Safe {
  constructor(value) { this.value = value; }
  toString() { return this.value; }
}

export const raw = (s) => new Safe(String(s));

const ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
export const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) => ESCAPES[c]);

function part(v) {
  if (v instanceof Safe) return v.value;
  if (Array.isArray(v)) return v.map(part).join('');
  if (v === null || v === undefined || v === false) return '';
  return esc(v);
}

/** Tagged template: every interpolated value is escaped unless it is Safe (or an array of Safe). */
export function html(strings, ...values) {
  let out = strings[0];
  values.forEach((v, i) => { out += part(v) + strings[i + 1]; });
  return new Safe(out);
}

export function render(el, content) {
  el.innerHTML = part(content);
}

export const $ = (sel, root = document) => root.querySelector(sel);
export const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

/** Delegated event listener: on(root, 'click', '[data-action=x]', (e, target) => ...). */
export function on(root, type, selector, handler) {
  root.addEventListener(type, (e) => {
    const target = e.target.closest(selector);
    if (target && root.contains(target)) handler(e, target);
  });
}

// ---------- formatting ----------

const dateFmt = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
const dateTimeFmt = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
});

/** "2025-03-10" or an ISO instant → "10 Mar 2025". Plain dates are not shifted by the time zone. */
export function fmtDate(v) {
  if (!v) return '—';
  if (/^\d{4}-\d{2}-\d{2}$/.test(v)) {
    const [y, m, d] = v.split('-').map(Number);
    return dateFmt.format(new Date(y, m - 1, d));
  }
  const d = new Date(v);
  return Number.isNaN(d.getTime()) ? String(v) : dateFmt.format(d);
}

export function fmtDateTime(v) {
  if (!v) return '—';
  const d = new Date(v);
  return Number.isNaN(d.getTime()) ? String(v) : dateTimeFmt.format(d);
}

export function fmtMoney(v) {
  if (v === null || v === undefined || v === '') return '—';
  return `৳ ${Number(v).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

export function todayIso() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

export function initials(name) {
  return (name || '?').split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('');
}

export const titleCase = (s) => String(s ?? '').toLowerCase().replace(/_/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase());

// ---------- badges ----------

const STATUS_VARIANT = {
  ACTIVE: 'ok', APPROVED: 'ok', COMPLETED: 'ok', ACCEPTED: 'info', ENABLED: 'ok',
  PENDING: 'warn', ARCHIVED: 'neutral', EXPIRED: 'neutral', CANCELLED: 'neutral',
  REJECTED: 'bad', SUSPENDED: 'bad', REVOKED: 'bad', DISABLED: 'bad', VOIDED: 'bad',
};

export function badge(text, variant = 'neutral') {
  return html`<span class="badge ${variant}">${text}</span>`;
}

export function statusBadge(status) {
  return badge(titleCase(status), STATUS_VARIANT[status] || 'neutral');
}

export const ROLE_LABELS = { ADMIN: 'Admin', SELLER: 'Seller', BUYER: 'Buyer', REPAIR_SHOP: 'Repair shop' };

export function roleBadges(roles = []) {
  return html`<span class="badges">${roles.map((r) => badge(ROLE_LABELS[r] || r, r === 'ADMIN' ? 'bad' : 'brand'))}</span>`;
}

/** Passport labels → text and colour for people, not machines. */
export const PASSPORT_LABELS = {
  VERIFIED_SERVICE_HISTORY: { text: 'Verified service history', hint: 'Serviced by an approved repair shop', variant: 'ok' },
  NO_SERVICE_HISTORY: { text: 'No service history yet', hint: 'No approved shop has recorded a service', variant: 'neutral' },
  HAS_VOIDED_RECORDS: { text: 'Has corrected records', hint: 'A shop or admin voided a record; corrections stay visible', variant: 'warn' },
  UNDER_WARRANTY: { text: 'Under warranty', hint: 'A warranty covers today', variant: 'ok' },
  WARRANTY_EXPIRED: { text: 'Warranty expired', hint: 'Every recorded warranty has ended', variant: 'warn' },
  ARCHIVED: { text: 'Archived', hint: 'The owner archived this product', variant: 'bad' },
};

export function passportLabelBadges(labels = []) {
  return html`<span class="badges">${labels.map((l) => badge(PASSPORT_LABELS[l]?.text || titleCase(l), PASSPORT_LABELS[l]?.variant || 'neutral'))}</span>`;
}

// ---------- feedback ----------

export function spinner() {
  return html`<span class="spinner" aria-hidden="true"></span>`;
}

export function loading(text = 'Loading…') {
  return html`<div class="page-loading">${spinner()} ${text}</div>`;
}

export function toast(message, kind = 'ok') {
  const box = document.getElementById('toasts');
  const el = document.createElement('div');
  el.className = `toast ${kind === 'bad' ? 'bad' : ''}`;
  el.textContent = message;
  box.appendChild(el);
  setTimeout(() => el.remove(), kind === 'bad' ? 6000 : 3500);
}

export function errorText(err) {
  if (!err) return 'Something went wrong.';
  return err.message || 'Something went wrong.';
}

/** Shows an ApiError on a form: the summary on top, field messages under their inputs. */
export function showFormError(form, err) {
  clearFormError(form);
  const box = form.querySelector('.form-error');
  const fields = err?.fieldErrors || {};
  const unplaced = [];
  for (const [name, msg] of Object.entries(fields)) {
    const input = form.querySelector(`[name="${CSS.escape(name)}"]`);
    if (input) {
      input.classList.add('invalid');
      const note = document.createElement('div');
      note.className = 'field-error';
      note.textContent = msg;
      input.closest('.field')?.appendChild(note) ?? input.after(note);
    } else {
      unplaced.push(msg);
    }
  }
  if (box) {
    const detail = Object.keys(fields).length ? 'Please correct the highlighted fields.' : errorText(err);
    box.textContent = [detail, ...unplaced].join(' ');
    box.classList.add('show');
  } else {
    toast(errorText(err), 'bad');
  }
  form.querySelector('.invalid')?.focus();
}

export function clearFormError(form) {
  form.querySelectorAll('.field-error').forEach((n) => n.remove());
  form.querySelectorAll('.invalid').forEach((n) => n.classList.remove('invalid'));
  const box = form.querySelector('.form-error');
  if (box) { box.textContent = ''; box.classList.remove('show'); }
}

export function formError() {
  return html`<div class="notice bad form-error" role="alert"></div>`;
}

/** Disables a button and shows a spinner while the promise runs. */
export async function busy(button, fn) {
  if (!button) return fn();
  const label = button.innerHTML;
  button.disabled = true;
  button.innerHTML = `${spinner()} ${label}`;
  try {
    return await fn();
  } finally {
    button.disabled = false;
    button.innerHTML = label;
  }
}

/** Form fields → object; empty strings become null when emptyAsNull is set. */
export function values(form, { emptyAsNull = true } = {}) {
  const out = {};
  for (const el of form.elements) {
    if (!el.name || el.disabled) continue;
    if (el.type === 'checkbox') out[el.name] = el.checked;
    else if (el.type === 'radio') { if (el.checked) out[el.name] = el.value; }
    else out[el.name] = emptyAsNull && el.value.trim() === '' ? null : el.value.trim();
  }
  return out;
}

// ---------- dialogs ----------

/**
 * A modal with a form. onSubmit(values, form) runs on submit; return false to keep it open.
 * Resolves with onSubmit's result, or null when cancelled.
 */
export function modal({ title, body, submitLabel = 'Save', danger = false, onSubmit }) {
  return new Promise((resolve) => {
    const dlg = document.createElement('dialog');
    dlg.className = 'modal';
    dlg.innerHTML = part(html`
      <form class="form" novalidate>
        <div class="modal-head"><h2>${title}</h2><button type="button" data-close aria-label="Close">×</button></div>
        <div class="modal-body stack">${formError()}${body}</div>
        <div class="modal-foot">
          <button type="button" class="btn secondary" data-close>Cancel</button>
          <button type="submit" class="btn ${danger ? 'danger' : ''}">${submitLabel}</button>
        </div>
      </form>`);
    document.body.appendChild(dlg);
    const form = dlg.querySelector('form');
    let result = null;
    const close = () => { dlg.close(); };
    dlg.addEventListener('close', () => { dlg.remove(); resolve(result); });
    dlg.querySelectorAll('[data-close]').forEach((b) => b.addEventListener('click', close));
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      clearFormError(form);
      const submit = form.querySelector('[type=submit]');
      try {
        const r = await busy(submit, () => onSubmit ? onSubmit(values(form), form) : values(form));
        if (r === false) return;
        result = r ?? true;
        close();
      } catch (err) {
        showFormError(form, err);
      }
    });
    dlg.showModal();
    form.querySelector('input:not([type=hidden]), select, textarea')?.focus();
  });
}

export async function confirmDialog(title, message, { confirmLabel = 'Confirm', danger = false, onConfirm } = {}) {
  const r = await modal({
    title, submitLabel: confirmLabel, danger,
    body: html`<p>${message}</p>`,
    onSubmit: async () => { if (onConfirm) await onConfirm(); return true; },
  });
  return r === true;
}

// ---------- paging ----------

export function pager({ page, totalPages, totalElements }, noun = 'items') {
  if (totalPages <= 1) return html`<div class="pager"><span>${totalElements} ${noun}</span><span></span></div>`;
  return html`<div class="pager">
    <span>${totalElements} ${noun} · page ${page + 1} of ${totalPages}</span>
    <span class="row">
      <button class="btn secondary sm" data-page="${page - 1}" ${page <= 0 ? raw('disabled') : ''}>Previous</button>
      <button class="btn secondary sm" data-page="${page + 1}" ${page >= totalPages - 1 ? raw('disabled') : ''}>Next</button>
    </span>
  </div>`;
}

export function emptyState(title, text, action) {
  return html`<div class="empty"><h3>${title}</h3><p>${text}</p>${action || ''}</div>`;
}

/** A labelled input; the label wraps the input, so clicking it focuses the input. */
export function field(label, input, hint) {
  return html`<label class="field"><span class="label">${label}</span>${input}${hint ? html`<span class="hint">${hint}</span>` : ''}</label>`;
}
