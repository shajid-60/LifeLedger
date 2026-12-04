// Pages anyone can open: home, passport lookup, public and full passport, repair shop directory.
import { get, session, pageOf, qs } from '../api.js';
import {
  html, render, raw, on, fmtDate, badge, statusBadge, passportLabelBadges, PASSPORT_LABELS,
  emptyState, pager, toast,
} from '../ui.js';
import { navigate } from '../nav.js';
import { timelineList, warrantyRows, serviceRecordRows, ownershipRows } from './common.js';

const CODE_PATTERN = /^[A-Za-z0-9]{6,20}$/;

function lookupForm(id = 'lookup') {
  return html`
    <form class="lookup" data-form="${id}" role="search">
      <input id="${id}-code" name="code" aria-label="Passport code" placeholder="Passport code, e.g. LLK7M2Q9XH4R" autocomplete="off" maxlength="20" required>
      <button class="btn lg" type="submit">Check</button>
    </form>`;
}

function bindLookup(el) {
  on(el, 'submit', 'form.lookup', (e, form) => {
    e.preventDefault();
    const code = form.code.value.trim().toUpperCase();
    if (!CODE_PATTERN.test(code)) {
      toast('A passport code has 6–20 letters and digits, like LLK7M2Q9XH4R.', 'bad');
      form.code.focus();
      return;
    }
    navigate(`#/passport/${encodeURIComponent(code)}`);
  });
}

const ICON = {
  shield: raw('<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/></svg>'),
  swap: raw('<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M17 3l4 4-4 4"/><path d="M3 7h18"/><path d="M7 21l-4-4 4-4"/><path d="M21 17H3"/></svg>'),
  qr: raw('<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="3" width="7" height="7"/><rect x="14" y="3" width="7" height="7"/><rect x="3" y="14" width="7" height="7"/><path d="M14 14h3v3h-3zM20 14v.01M14 20h.01M17 20h4v-3"/></svg>'),
};

const EXAMPLE_CODE = 'LLK7M2Q9XH4R';
const CHECK = raw('<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m5 12 5 5 9-10"/></svg>');
const ARROW = raw('<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6"/></svg>');

function passportPreview() {
  const services = [
    ['21 Oct 2025', 'Inspection', 'Pre-sale inspection, all checks passed', 'TechCare Service Centre'],
    ['8 Apr 2025', 'Repair', 'Battery replaced with a genuine 54Wh pack', 'TechCare Service Centre'],
    ['12 Mar 2024', 'Maintenance', 'Fans cleaned, thermal compound replaced', 'TechCare Service Centre'],
  ];
  return html`
    <div class="preview" aria-label="Example device passport">
      <div class="preview-head">
        <div><div class="kicker">Device passport</div><div class="preview-title">Dell Latitude 7440</div></div>
        <span class="preview-chip">Laptop</span>
      </div>
      <div class="preview-code"><span class="mono">${EXAMPLE_CODE}</span><span class="verified">${CHECK} Verified</span></div>
      <div class="preview-stats">
        <div><span>Services</span><b>3</b></div>
        <div><span>Last service</span><b>21 Oct 2025</b></div>
        <div><span>Warranty</span><b class="ok-text">To Feb 2027</b></div>
      </div>
      <ol class="preview-timeline">${services.map(([date, type, text, shop]) => html`
        <li><span class="t-dot"></span><div><div class="t-top"><b>${type}</b><span>${date}</span></div><p>${text}</p><small>${shop}</small></div></li>`)}
      </ol>
      <div class="float-chip">${CHECK}<div><b>Ownership transferred</b><small>Accepted by the buyer · 15 Jul 2025</small></div></div>
    </div>`;
}

export async function home({ el }) {
  const user = session.user();
  render(el, html`
    <section class="hero">
      <div class="hero-inner">
        <div class="hero-copy">
          <a class="pill" href="/passport/${EXAMPLE_CODE}"><span class="pill-tag">Live</span> See a real device passport ${ARROW}</a>
          <h1>Know the <span class="accent">real history</span> of a device before you buy it.</h1>
          <p class="lead">LifeLedger gives every laptop and desktop a digital passport. Approved repair shops record each service, owners hand devices over through a checked transfer, and anyone can scan the QR code to see a verified summary.</p>
          ${lookupForm('hero')}
          <ul class="hero-points">
            <li>${CHECK} No account needed to check</li>
            <li>${CHECK} Serial numbers stay private</li>
            <li>${CHECK} Records from approved shops only</li>
          </ul>
        </div>
        <div class="hero-visual">${passportPreview()}</div>
      </div>
      <div class="brands" aria-label="Device brands">
        <span class="brands-label">Passports for devices from</span>
        <span>Dell</span><span>HP</span><span>Lenovo</span><span>Apple</span><span>ASUS</span><span>Acer</span>
      </div>
    </section>

    <section class="band">
      <div class="section">
        <span class="section-eyebrow">Why LifeLedger</span>
        <h2>Trust you can check</h2>
        <p class="sub">Second-hand devices change hands with nothing but the seller's word. LifeLedger turns that into a record nobody can quietly edit.</p>
        <div class="grid grid-3">
          <div class="card feature"><div class="icon">${ICON.shield}</div><h3>Verified service history</h3>
            <p>Only repair shops approved by an admin can add service records. Mistakes are voided with a reason, never deleted, so corrections stay visible.</p></div>
          <div class="card feature"><div class="icon">${ICON.swap}</div><h3>Safe ownership transfer</h3>
            <p>The seller offers the device, the buyer accepts, the seller completes. Ownership, history and access move together in one step.</p></div>
          <div class="card feature"><div class="icon">${ICON.qr}</div><h3>Scan a QR, see the truth</h3>
            <p>Every device carries a QR code. Scanning it opens a public passport with services and warranty status, never the serial number or owner.</p></div>
        </div>
      </div>
    </section>

    <section class="section facts">
      <div><b>0</b><span>service records ever deleted. A mistake is voided with a reason and stays visible.</span></div>
      <div><b>24 h</b><span>for a shop to correct a record. After that it is locked for good.</span></div>
      <div><b>3 steps</b><span>to hand over a device: offer, accept, complete. No one can take it.</span></div>
      <div><b>1 scan</b><span>to see a device's verified service dates and warranty, no login needed.</span></div>
    </section>

    <section class="section">
      <span class="section-eyebrow">How it works</span>
      <h2>Four roles, one shared record</h2>
      <p class="sub">Each person adds only what they can vouch for.</p>
      <div class="grid grid-4 steps">
        <div class="card"><div class="who">Seller</div><h3>Register the device</h3><p>Add brand, model and serial number. Each category checks its own rules. Print the QR code.</p></div>
        <div class="card"><div class="who">Repair shop</div><h3>Record every service</h3><p>Apply once, get approved by an admin, then add repairs, maintenance and inspections with the parts used.</p></div>
        <div class="card"><div class="who">Buyer</div><h3>Check before paying</h3><p>Scan the QR code. Ask the seller to share the full history, then accept the ownership transfer.</p></div>
        <div class="card"><div class="who">Admin</div><h3>Keep it honest</h3><p>Approve repair shops, manage accounts and read the audit log of every change.</p></div>
      </div>
    </section>

    <section class="section">
      <div class="cta-panel">
        <div>
          <h2>Selling a laptop? Give the buyer proof.</h2>
          <p>Register it in a minute, get its QR code, and let its service history speak for it.</p>
        </div>
        <div class="cta-actions">
          ${user
            ? html`<a class="btn lg" href="#/dashboard">Go to your dashboard</a>`
            : html`<a class="btn lg" href="#/register">Create a free account</a>`}
          <a class="btn secondary lg" href="#/shops">Find a repair shop</a>
        </div>
      </div>
    </section>`);
  bindLookup(el);
}

export async function lookup({ el }) {
  render(el, html`
    <div class="passport stack">
      <div class="page-head"><div><h1>Check a device passport</h1>
        <p>Scan the QR code on the device with your phone camera, or type the passport code printed under it.</p></div></div>
      <div class="card card-body stack">
        ${lookupForm('page')}
        <p class="muted small">The public passport shows the model, verified service dates and warranty status. It never shows the serial number or the owner.</p>
      </div>
    </div>`);
  bindLookup(el);
  el.querySelector('input[name=code]')?.focus();
}

function labelList(labels = []) {
  return html`<div class="label-list">${labels.map((l) => {
    const info = PASSPORT_LABELS[l] || { text: l, hint: '', variant: 'neutral' };
    return html`<div class="label-item ${info.variant}"><span class="dot"></span><div><b>${info.text}</b><span>${info.hint}</span></div></div>`;
  })}</div>`;
}

export async function passport({ el, params }) {
  const code = params.code.toUpperCase();
  let p;
  try {
    p = await get(`/passport/${encodeURIComponent(code)}`);
  } catch (err) {
    if (err.status === 404 || err.status === 400) {
      render(el, html`<div class="passport">${emptyState('No passport with this code',
        `We could not find a device with the code ${code}. Check the letters and digits and try again.`,
        html`<a class="btn" href="#/passport">Try another code</a>`)}</div>`);
      return;
    }
    throw err;
  }
  const user = session.user();
  const shareUrl = `${location.origin}/passport/${p.publicCode}`;
  const fullHref = `#/passport/${p.publicCode}/full`;

  render(el, html`
    <div class="passport stack">
      <div class="crumbs"><a href="#/passport">Passports</a> / ${p.publicCode}</div>
      <article class="card passport-card">
        <div class="passport-top">
          <span class="category">${p.category?.name || ''}</span>
          <div class="kicker">LifeLedger device passport</div>
          <h1>${p.brand} ${p.model}</h1>
          <div class="code">${p.publicCode}</div>
        </div>
        <div class="passport-stats">
          <div><div class="label">Verified services</div><div class="value">${p.verifiedServiceCount}</div></div>
          <div><div class="label">Last service</div><div class="value">${p.lastServiceDate ? fmtDate(p.lastServiceDate) : 'None yet'}</div></div>
          <div><div class="label">Warranty</div><div class="value">${p.underWarranty ? 'Covered today' : 'Not covered'}</div></div>
        </div>
        <div class="card-body stack">
          ${p.status === 'ARCHIVED' ? html`<div class="notice warn">The owner has archived this product.</div>` : ''}
          <div><h3 style="margin-bottom:10px">What this passport says</h3>${labelList(p.labels)}</div>
          <div>
            <h3 style="margin-bottom:10px">Service dates</h3>
            ${p.serviceDates?.length
              ? html`<div class="badges">${p.serviceDates.map((d) => badge(fmtDate(d), 'brand'))}</div>`
              : html`<p class="muted">No verified service has been recorded yet.</p>`}
          </div>
          <dl class="facts">
            <dt>Category</dt><dd>${p.category?.name || '—'}</dd>
            <dt>On LifeLedger since</dt><dd>${fmtDate(p.registeredAt)}</dd>
            <dt>Status</dt><dd>${statusBadge(p.status)}</dd>
          </dl>
          <p class="muted small">For privacy the public passport never shows the serial number, the owner, costs or repair details.</p>
        </div>
        <div class="card-foot row" style="justify-content:space-between">
          <div class="row">
            ${user
              ? html`<a class="btn" href="${fullHref}">View full history</a>`
              : html`<a class="btn" href="#/login?next=${encodeURIComponent(fullHref)}">Log in for the full history</a>`}
            ${session.hasRole('REPAIR_SHOP') ? html`<a class="btn secondary" href="#/shop?tab=add&code=${p.publicCode}">Add a service record</a>` : ''}
          </div>
          <button class="btn ghost" type="button" data-action="copy">Copy link</button>
        </div>
      </article>
      ${user ? '' : html`<p class="muted small" style="text-align:center">The full history (repairs, parts, warranties and owners) is visible to the owner and to buyers the owner shares it with.</p>`}
    </div>`);

  on(el, 'click', '[data-action=copy]', async () => {
    try {
      await navigator.clipboard.writeText(shareUrl);
      toast('Passport link copied.');
    } catch {
      prompt('Copy this link:', shareUrl);
    }
  });
}

export async function fullPassport({ el, params }) {
  const code = params.code.toUpperCase();
  let f;
  try {
    f = await get(`/passport/${encodeURIComponent(code)}/full`);
  } catch (err) {
    if (err.status === 403) {
      render(el, html`<div class="passport">${emptyState('The full history has not been shared with you',
        'Only the owner, buyers the owner shares it with, and admins can see the full history. Ask the owner to share it with your account email.',
        html`<a class="btn secondary" href="#/passport/${code}">Back to the public passport</a>`)}</div>`);
      return;
    }
    if (err.status === 404) {
      render(el, emptyState('No passport with this code', '', html`<a class="btn" href="#/passport">Try another code</a>`));
      return;
    }
    throw err;
  }
  const p = f.product;
  const me = session.user();
  const isOwner = me && f.owner?.id === me.id;

  render(el, html`
    <div class="stack">
      <div class="page-head">
        <div>
          <div class="crumbs"><a href="#/passport/${p.publicCode}">Passport ${p.publicCode}</a> / Full history</div>
          <h1>${p.brand} ${p.model}</h1>
          <div class="mt">${passportLabelBadges(f.labels)}</div>
        </div>
        <div class="actions">
          ${isOwner || session.hasRole('ADMIN') ? html`<a class="btn" href="#/products/${p.id}">Manage product</a>` : ''}
          <a class="btn secondary" href="#/passport/${p.publicCode}">Public view</a>
        </div>
      </div>
      <div class="grid grid-2">
        <div class="card"><div class="card-head"><h2>Device</h2></div><div class="card-body">
          <dl class="facts">
            <dt>Passport code</dt><dd class="mono">${p.publicCode}</dd>
            <dt>Serial number</dt><dd class="mono">${p.serialNumber}</dd>
            <dt>Category</dt><dd>${p.category?.name}</dd>
            <dt>Purchase date</dt><dd>${fmtDate(p.purchaseDate)}</dd>
            <dt>Current owner</dt><dd>${f.owner?.name || '—'}${isOwner ? ' (you)' : ''}</dd>
            <dt>Status</dt><dd>${statusBadge(p.status)}</dd>
          </dl></div></div>
        <div class="card"><div class="card-head"><h2>Timeline</h2></div><div class="card-body">${timelineList(f.timeline)}</div></div>
      </div>
      <div class="card"><div class="card-head"><h2>Service records</h2></div>${serviceRecordRows(f.serviceRecords)}</div>
      <div class="grid grid-2">
        <div class="card"><div class="card-head"><h2>Warranties</h2></div>${warrantyRows(f.warranties)}</div>
        <div class="card"><div class="card-head"><h2>Owners</h2></div>${ownershipRows(f.ownershipHistory)}</div>
      </div>
    </div>`);
}

export async function shops({ el, query }) {
  const search = query.get('search') || '';
  const page = Number(query.get('page') || 0);
  const data = pageOf(await get(`/repair-shops${qs({ search, page, size: 12, sort: 'name,asc' })}`));
  render(el, html`
    <div class="stack">
      <div class="page-head"><div><h1>Approved repair shops</h1><p>Every shop here was checked and approved by a LifeLedger admin. Only these shops can add service records.</p></div>
        ${session.user() ? html`<div class="actions"><a class="btn secondary" href="#/shop">Run a repair shop? Apply</a></div>` : ''}</div>
      <form class="toolbar" data-form="search">
        <input type="search" name="search" value="${search}" placeholder="Search by name or address">
        <button class="btn secondary" type="submit">Search</button>
      </form>
      ${data.items.length
        ? html`<div class="grid grid-3">${data.items.map((s) => html`
            <div class="card card-body stack" style="gap:8px">
              <div class="row" style="justify-content:space-between"><h3>${s.name}</h3>${badge('Approved', 'ok')}</div>
              <p class="muted">${s.address}</p>
              <p class="small">Licence <span class="mono">${s.licenceNo}</span></p>
              <p class="small muted">Approved ${fmtDate(s.approvedAt)}</p>
            </div>`)}</div>
          <div class="card">${pager(data, 'shops')}</div>`
        : html`<div class="card">${emptyState(search ? 'No shop matches your search' : 'No approved shops yet', 'Check back soon.')}</div>`}
    </div>`);
  on(el, 'submit', '[data-form=search]', (e, form) => {
    e.preventDefault();
    navigate(`#/shops${qs({ search: form.search.value.trim() })}`);
  });
  on(el, 'click', '[data-page]', (e, b) => navigate(`#/shops${qs({ search, page: b.dataset.page })}`));
}
