// Ownership transfers: incoming (to accept or reject) and outgoing (to cancel or complete).
import { get, post, session, pageOf, qs } from '../api.js';
import { html, render, on, toast, confirmDialog, fmtDateTime, statusBadge, emptyState, pager } from '../ui.js';
import { navigate, reload } from '../nav.js';

const ACTIONS = {
  accept: { title: 'Accept this transfer?', text: 'The seller can then complete it, and the device becomes yours.', label: 'Accept', done: 'Accepted. The seller will now complete the transfer.' },
  reject: { title: 'Reject this transfer?', text: 'The device stays with the seller.', label: 'Reject', danger: true, done: 'Transfer rejected.' },
  cancel: { title: 'Cancel this transfer?', text: 'The buyer will no longer be able to accept it.', label: 'Cancel transfer', danger: true, done: 'Transfer cancelled.' },
  complete: { title: 'Complete this transfer?', text: 'The buyer becomes the owner straight away and your shared links for this device are revoked. This cannot be undone.', label: 'Complete transfer', done: 'Transfer complete. The device has a new owner.' },
};

export async function list({ el, query }) {
  const direction = query.get('direction') === 'outgoing' ? 'outgoing' : 'incoming';
  const page = Number(query.get('page') || 0);
  const me = session.user();
  const [data, incomingAll] = await Promise.all([
    get(`/ownership-transfers${qs({ direction, page, size: 15, sort: 'createdAt,desc' })}`).then(pageOf),
    get(`/ownership-transfers${qs({ direction: 'incoming', size: 100 })}`).then(pageOf),
  ]);
  const waiting = incomingAll.items.filter((t) => t.status === 'PENDING').length;

  const actionsFor = (t) => {
    const btn = (a, cls = 'secondary') => html`<button class="btn ${cls} sm" data-act="${a}" data-id="${t.id}">${ACTIONS[a].label}</button>`;
    if (direction === 'incoming' && t.status === 'PENDING') return [btn('accept', ''), btn('reject', 'danger-outline')];
    if (direction === 'outgoing' && t.status === 'PENDING') return [btn('cancel', 'danger-outline')];
    if (direction === 'outgoing' && t.status === 'ACCEPTED') return [btn('complete', ''), btn('cancel', 'danger-outline')];
    if (t.status === 'COMPLETED' && t.toUser?.id === me.id) return [html`<a class="btn secondary sm" href="#/products/${t.productId}">Open product</a>`];
    return [];
  };

  render(el, html`
    <div class="stack">
      <div class="page-head"><div><h1>Ownership transfers</h1>
        <p>A transfer moves a device from seller to buyer in three steps: the seller starts it, the buyer accepts, the seller completes.</p></div>
        ${session.hasRole('SELLER') ? html`<div class="actions"><a class="btn secondary" href="#/products">Start one from a product</a></div>` : ''}</div>
      <div class="tabs" role="tablist">
        <button role="tab" data-dir="incoming" aria-selected="${direction === 'incoming'}">To me${waiting ? html`<span class="count">${waiting}</span>` : ''}</button>
        <button role="tab" data-dir="outgoing" aria-selected="${direction === 'outgoing'}">From me</button>
      </div>
      <div class="card">
        ${data.items.length
          ? html`<div class="table-wrap"><table class="table">
              <thead><tr><th>Product</th><th>${direction === 'incoming' ? 'From' : 'To'}</th><th>Status</th><th>Started</th><th>Accepted</th><th>Completed</th><th></th></tr></thead>
              <tbody>${data.items.map((t) => html`<tr>
                <td>${direction === 'outgoing' && t.status !== 'COMPLETED'
                  ? html`<a href="#/products/${t.productId}"><b>Product #${t.productId}</b></a>` : html`<b>Product #${t.productId}</b>`}</td>
                <td>${direction === 'incoming' ? t.fromUser?.name : t.toUser?.name}</td>
                <td>${statusBadge(t.status)}</td>
                <td class="nowrap small">${fmtDateTime(t.createdAt)}</td>
                <td class="nowrap small">${fmtDateTime(t.acceptedAt)}</td>
                <td class="nowrap small">${fmtDateTime(t.completedAt)}</td>
                <td><div class="actions">${actionsFor(t)}</div></td>
              </tr>`)}</tbody></table></div>
            ${pager(data, 'transfers')}`
          : emptyState(direction === 'incoming' ? 'No transfers to you' : 'No transfers from you',
              direction === 'incoming'
                ? 'When a seller transfers a device to your account email, it appears here for you to accept.'
                : 'Start a transfer from one of your products.')}
      </div>
      ${direction === 'incoming' && waiting ? html`<p class="muted small">Before accepting, ask the seller for the passport code or QR code and check the device's history.</p>` : ''}
    </div>`);

  on(el, 'click', '[data-dir]', (e, b) => navigate(`#/transfers?direction=${b.dataset.dir}`));
  on(el, 'click', '[data-page]', (e, b) => navigate(`#/transfers${qs({ direction, page: b.dataset.page })}`));
  on(el, 'click', '[data-act]', async (e, b) => {
    const a = ACTIONS[b.dataset.act];
    const ok = await confirmDialog(a.title, a.text, {
      confirmLabel: a.label, danger: a.danger, onConfirm: () => post(`/ownership-transfers/${b.dataset.id}/${b.dataset.act}`),
    });
    if (ok) { toast(a.done); reload(); }
  });
}
