// LifeLedger website: router, page frame and navigation.
import { session, logout, refreshUser } from './api.js';
import { navigate, setRenderer } from './nav.js';
import { html, render, raw, on, initials, roleBadges, toast, loading, emptyState } from './ui.js';
import * as pub from './views/public.js';
import * as account from './views/account.js';
import * as products from './views/products.js';
import * as transfers from './views/transfers.js';
import * as shop from './views/shop.js';
import * as admin from './views/admin.js';

const ROUTES = [
  { path: '/', view: pub.home, wide: true, title: 'Home' },
  { path: '/passport', view: pub.lookup, title: 'Check a passport' },
  { path: '/passport/:code', view: pub.passport, title: 'Passport' },
  { path: '/passport/:code/full', view: pub.fullPassport, auth: true, title: 'Full history' },
  { path: '/shops', view: pub.shops, title: 'Repair shops' },
  { path: '/login', view: account.login, guestOnly: true, title: 'Log in' },
  { path: '/register', view: account.register, guestOnly: true, title: 'Create an account' },
  { path: '/dashboard', view: account.dashboard, auth: true, title: 'Dashboard' },
  { path: '/profile', view: account.profile, auth: true, title: 'Profile' },
  { path: '/products', view: products.list, auth: true, title: 'Products' },
  { path: '/products/new', view: products.create, auth: true, roles: ['SELLER'], title: 'Register a product' },
  { path: '/products/:id', view: products.detail, auth: true, title: 'Product' },
  { path: '/transfers', view: transfers.list, auth: true, title: 'Transfers' },
  { path: '/shop', view: shop.workspace, auth: true, title: 'Repair shop' },
  { path: '/admin', view: admin.overview, auth: true, roles: ['ADMIN'], title: 'Admin overview' },
  { path: '/admin/users', view: admin.users, auth: true, roles: ['ADMIN'], title: 'Users' },
  { path: '/admin/shops', view: admin.shops, auth: true, roles: ['ADMIN'], title: 'Repair shop applications' },
  { path: '/admin/audit', view: admin.audit, auth: true, roles: ['ADMIN'], title: 'Audit log' },
];

function match(path) {
  for (const route of ROUTES) {
    const names = [];
    const pattern = new RegExp(`^${route.path.replace(/:(\w+)/g, (_, n) => { names.push(n); return '([^/]+)'; })}/?$`);
    const m = path.match(pattern);
    if (m) {
      const params = {};
      names.forEach((n, i) => { params[n] = decodeURIComponent(m[i + 1]); });
      return { route, params };
    }
  }
  return null;
}

function currentLocation() {
  const hash = location.hash.replace(/^#/, '') || '/';
  const [path, query = ''] = hash.split('?');
  return { path: path || '/', query: new URLSearchParams(query), hash: `#${hash}` };
}

let renderCount = 0;

async function renderRoute() {
  const main = document.getElementById('main');
  const { path, query, hash } = currentLocation();
  const found = match(path);
  const user = session.user();

  closeMenus();
  renderHeader(path);

  if (found?.route.auth && !user) {
    location.replace(`#/login?next=${encodeURIComponent(hash)}`);
    return;
  }
  if (found?.route.guestOnly && user) {
    location.replace('#/dashboard');
    return;
  }

  const view = document.createElement('div');
  view.className = 'view';
  main.replaceChildren(view);
  main.classList.toggle('wide', Boolean(found?.route.wide));
  window.scrollTo(0, 0);
  const myRender = ++renderCount;

  if (!found) {
    document.title = 'Not found · LifeLedger';
    render(view, emptyState('Page not found', 'That address does not exist on LifeLedger.', html`<a class="btn" href="#/">Go home</a>`));
    return;
  }
  const { route, params } = found;
  document.title = `${route.title} · LifeLedger`;
  if (route.roles && !route.roles.some((r) => session.hasRole(r))) {
    render(view, emptyState('Not available for your account',
      `This page is for ${route.roles.map((r) => r.toLowerCase().replace('_', ' ')).join(' or ')} accounts.`,
      html`<a class="btn" href="#/dashboard">Back to dashboard</a>`));
    return;
  }

  render(view, loading());
  try {
    await route.view({ el: view, params, query, isCurrent: () => myRender === renderCount });
  } catch (err) {
    if (myRender !== renderCount) return;
    console.error(err);
    const notFound = err?.status === 404;
    const forbidden = err?.status === 403;
    render(view, emptyState(
      notFound ? 'Not found' : forbidden ? 'You do not have access' : 'Something went wrong',
      err?.message || 'Please try again.',
      html`<a class="btn secondary" href="#/dashboard">Back</a>`));
  }
}

// ---------- header and footer ----------

const LOGO = raw(`<svg class="brand-mark" viewBox="0 0 32 32" aria-hidden="true"><rect width="32" height="32" rx="8" fill="#0f766e"/><path d="M10 8h4v13h8v3H10z" fill="#fff"/><circle cx="22" cy="11" r="3" fill="#5eead4"/></svg>`);

function link(href, text, path) {
  const target = href.replace(/^#/, '');
  const active = target === '/' ? path === '/' : path === target || path.startsWith(`${target}/`);
  return html`<a href="${href}" class="${active ? 'active' : ''}">${text}</a>`;
}

function renderHeader(path) {
  const user = session.user();
  const has = (r) => session.hasRole(r);
  const header = document.getElementById('site-header');
  const links = user
    ? [
      link('#/dashboard', 'Dashboard', path),
      link('#/products', 'Products', path),
      link('#/transfers', 'Transfers', path),
      !has('ADMIN') || has('REPAIR_SHOP') ? link('#/shop', 'Repair shop', path) : '',
      link('#/passport', 'Check a passport', path),
      has('ADMIN') ? html`
        <div class="nav-menu" data-menu>
          <button type="button" aria-haspopup="true" data-menu-toggle>Admin ▾</button>
          <div class="menu">
            <a href="#/admin">Overview</a>
            <a href="#/admin/shops">Repair shop applications</a>
            <a href="#/admin/users">Users</a>
            <a href="#/admin/audit">Audit log</a>
          </div>
        </div>` : '',
    ]
    : [
      link('#/', 'Home', path),
      link('#/passport', 'Check a passport', path),
      link('#/shops', 'Repair shops', path),
    ];

  const right = user
    ? html`
      <div class="nav-menu" data-menu>
        <button type="button" class="user-btn" aria-haspopup="true" data-menu-toggle>
          <span class="avatar">${initials(user.name)}</span><span>${user.name.split(' ')[0]}</span> ▾
        </button>
        <div class="menu">
          <div class="menu-head"><b>${user.name}</b><small>${user.email}</small><div class="mt">${roleBadges(user.roles)}</div></div>
          <a href="#/profile">Profile and password</a>
          <a href="#/shops">Repair shop directory</a>
          <button type="button" data-action="logout">Log out</button>
        </div>
      </div>`
    : html`<a class="btn ghost" href="#/login">Log in</a><a class="btn" href="#/register">Create account</a>`;

  render(header, html`
    <nav class="nav" aria-label="Main">
      <a class="brand" href="${user ? '#/dashboard' : '#/'}">${LOGO}<span>LifeLedger</span></a>
      <button type="button" class="nav-toggle" aria-label="Menu" data-action="nav-toggle">☰ Menu</button>
      <div class="nav-links">${links}</div>
      <div class="nav-right">${right}</div>
    </nav>`);
}

function renderFooter() {
  render(document.getElementById('site-footer'), html`
    <div class="footer-inner">
      <div class="footer-brand">
        <a class="brand" href="#/">${LOGO}<span>LifeLedger</span></a>
        <p>Digital passports for laptops and desktops: verified service history, warranties and owners behind one QR code.</p>
      </div>
      <nav class="footer-col" aria-label="Product">
        <h4>Product</h4>
        <a href="#/passport">Check a passport</a>
        <a href="#/shops">Repair shops</a>
        <a href="#/register">Create an account</a>
      </nav>
      <nav class="footer-col" aria-label="For business">
        <h4>For business</h4>
        <a href="#/shop">Become a repair shop</a>
        <a href="#/products/new">Register a device</a>
        <a href="#/login">Log in</a>
      </nav>
      <nav class="footer-col" aria-label="Developers">
        <h4>Developers</h4>
        <a href="/swagger-ui/index.html">API documentation</a>
        <a href="/actuator/health">Service status</a>
        <a href="https://github.com/shajid-60/LifeLedger" rel="noopener">Source code</a>
      </nav>
    </div>
    <div class="footer-bottom">
      <span>© ${new Date().getFullYear()} LifeLedger</span>
      <span>CSE 3220 Software Engineering Lab · Khulna University of Engineering &amp; Technology</span>
    </div>`);
}

function closeMenus() {
  document.querySelectorAll('[data-menu].open').forEach((m) => m.classList.remove('open'));
}

function bindHeader() {
  const header = document.getElementById('site-header');
  on(header, 'click', '[data-menu-toggle]', (e, btn) => {
    e.stopPropagation();
    const menu = btn.closest('[data-menu]');
    const wasOpen = menu.classList.contains('open');
    closeMenus();
    menu.classList.toggle('open', !wasOpen);
  });
  on(header, 'click', '[data-action=nav-toggle]', () => {
    header.querySelector('.nav').classList.toggle('open');
  });
  on(header, 'click', '[data-action=logout]', async () => {
    await logout();
    toast('You are logged out.');
    navigate('#/');
  });
  on(header, 'click', '.menu a, .nav-links > a', () => {
    closeMenus();
    header.querySelector('.nav')?.classList.remove('open');
  });
  document.addEventListener('click', (e) => {
    if (!e.target.closest('[data-menu]')) closeMenus();
  });
  document.addEventListener('keydown', (e) => { if (e.key === 'Escape') closeMenus(); });
}

// ---------- start ----------

async function start() {
  // QR codes open /passport/{code}: show that passport inside the single-page site
  const qr = location.pathname.match(/^\/passport\/([^/]+)\/?$/);
  if (qr) history.replaceState(null, '', `/#/passport/${qr[1]}`);

  window.addEventListener('lifeledger:session-ended', () => {
    toast('Your session has ended. Please log in again.', 'bad');
    const { hash } = currentLocation();
    if (!hash.startsWith('#/login')) location.hash = `#/login?next=${encodeURIComponent(hash)}`;
  });
  setRenderer(renderRoute);
  window.addEventListener('hashchange', renderRoute);
  bindHeader();
  renderFooter();
  if (session.get()) await refreshUser();
  renderRoute();
}

start();
