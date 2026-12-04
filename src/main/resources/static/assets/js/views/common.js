// Pieces shared by several pages: timeline, warranties, service records, ownership history.
import { html, fmtDate, fmtDateTime, fmtMoney, badge, titleCase, emptyState } from '../ui.js';

const TIMELINE_ICON = { SERVICE: 'Service', OWNERSHIP: 'Ownership', WARRANTY: 'Warranty' };

export function timelineList(events = []) {
  if (!events.length) return emptyState('Nothing recorded yet', 'Registrations, services, warranties and transfers appear here.');
  return html`<ol class="timeline">${events.map((e) => html`
    <li class="${e.type} ${e.voided ? 'voided' : ''}">
      <span class="node" aria-hidden="true"></span>
      <div class="when">${e.type === 'OWNERSHIP' ? fmtDateTime(e.date) : fmtDate(String(e.date).slice(0, 10))} · ${TIMELINE_ICON[e.type] || titleCase(e.type)}${e.voided ? ' · voided' : ''}</div>
      <div class="what">${e.title}</div>
    </li>`)}</ol>`;
}

export function warrantyRows(warranties = [], { actions } = {}) {
  if (!warranties.length) return emptyState('No warranties', 'Warranties the owner adds show here.');
  return html`<div class="table-wrap"><table class="table">
    <thead><tr><th>Provider</th><th>From</th><th>Until</th><th>Terms</th><th>Status</th>${actions ? html`<th></th>` : ''}</tr></thead>
    <tbody>${warranties.map((w) => html`<tr>
      <td><b>${w.provider}</b></td>
      <td class="nowrap">${fmtDate(w.startDate)}</td>
      <td class="nowrap">${fmtDate(w.endDate)}</td>
      <td>${w.terms || '—'}</td>
      <td>${w.active ? badge('Active', 'ok') : badge('Not active', 'neutral')}</td>
      ${actions ? html`<td>${actions(w)}</td>` : ''}
    </tr>`)}</tbody></table></div>`;
}

export function partsText(parts = []) {
  if (!parts.length) return '—';
  return parts.map((p) => `${p.quantity} × ${p.name}${p.genuine ? '' : ' (non-genuine)'}`).join(', ');
}

export function safeLink(url, text) {
  return /^https?:\/\//i.test(url || '') ? html`<a href="${url}" target="_blank" rel="noopener noreferrer">${text}</a>` : '';
}

export function serviceRecordRows(records = [], { actions, showProduct = false } = {}) {
  if (!records.length) return emptyState('No service records', 'Approved repair shops add a record each time they service the device.');
  return html`<div class="table-wrap"><table class="table">
    <thead><tr><th>Date</th>${showProduct ? html`<th>Product</th>` : ''}<th>Type</th><th>Shop</th><th>Work done</th><th>Parts</th><th class="right">Cost</th><th>Status</th>${actions ? html`<th></th>` : ''}</tr></thead>
    <tbody>${records.map((r) => html`<tr class="${r.voided ? 'voided' : ''}">
      <td class="nowrap">${fmtDate(r.serviceDate)}</td>
      ${showProduct ? html`<td class="nowrap">#${r.productId}</td>` : ''}
      <td>${titleCase(r.serviceType)}</td>
      <td>${r.repairShop?.name || '—'}</td>
      <td>${r.description}${r.evidenceUrl ? html`<div class="small">${safeLink(r.evidenceUrl, 'Evidence')}</div>` : ''}
        ${r.voided ? html`<div class="small muted">Voided: ${r.voidReason || 'no reason given'}</div>` : ''}</td>
      <td class="small">${partsText(r.parts)}</td>
      <td class="right nowrap">${fmtMoney(r.cost)}</td>
      <td>${r.voided ? badge('Voided', 'bad') : badge('Verified', 'ok')}</td>
      ${actions ? html`<td>${actions(r)}</td>` : ''}
    </tr>`)}</tbody></table></div>`;
}

export function ownershipRows(history = []) {
  if (!history.length) return emptyState('No owners recorded', '');
  return html`<div class="table-wrap"><table class="table">
    <thead><tr><th>Owner</th><th>From</th><th>Until</th></tr></thead>
    <tbody>${history.map((h) => html`<tr>
      <td><b>${h.owner?.name || '—'}</b> ${h.ownedTo ? '' : badge('Current owner', 'ok')}</td>
      <td class="nowrap">${fmtDateTime(h.ownedFrom)}</td>
      <td class="nowrap">${h.ownedTo ? fmtDateTime(h.ownedTo) : '—'}</td>
    </tr>`)}</tbody></table></div>`;
}
