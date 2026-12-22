'use strict';
// Which screens and buttons appear comes from the permissions the server sends. The server checks every call again.

const $ = (id) => document.getElementById(id);
const ROLE_NAMES = { ADMIN: 'Admin', MANAGER: 'Management', COUNTER_STAFF: 'Booking counter', FINANCE: 'Finance' };
const STORAGE_KEY = 'prasadam.session';

let session = stored();   // {accessToken, refreshToken, username, phone}
let temples = [];
let renewing = null;      // one refresh at a time: a refresh token works only once
let lastAttempt = null;   // the Idempotency-Key of an order that has not succeeded yet
let orderPage = 1;
let editing = null;       // the item open in the edit form

// ---------- session and API ----------

function stored() {
  try { return JSON.parse(sessionStorage.getItem(STORAGE_KEY)); } catch { return null; }
}

function keep(next) {
  session = next;
  try {
    if (next) sessionStorage.setItem(STORAGE_KEY, JSON.stringify(next));
    else sessionStorage.removeItem(STORAGE_KEY);
  } catch { /* storage is blocked, so the sign-in lasts until the page is reloaded */ }
}

function signedIn(tokens, username) {
  keep({ accessToken: tokens.accessToken, refreshToken: tokens.refreshToken, username, phone: tokens.account.phone });
}

async function api(method, path, body, headers = {}, retry = true) {
  const token = session?.accessToken;
  const response = await fetch('/api/v1' + path, {
    method,
    headers: {
      ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
      ...headers,
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  if (response.status === 401 && token && retry && !path.startsWith('/auth/')) {
    if (await renew(token)) return api(method, path, body, headers, false);
    showSignIn();
    throw new Error('Your session ended. Sign in again');
  }
  if (response.status === 204) return null;
  const payload = await response.json().catch(() => null);
  if (!response.ok || !payload) {
    const details = Object.values(payload?.errors ?? {}).join('. ');
    const message = payload?.message ?? `Request failed (${response.status})`;
    throw new Error(details ? `${message}: ${details}` : message);
  }
  return payload.data;
}

function renew(staleToken) {
  if (!session) return Promise.resolve(false);
  if (session.accessToken !== staleToken) return Promise.resolve(true);
  renewing ??= api('POST', '/auth/refresh', { refreshToken: session.refreshToken })
    .then((tokens) => { signedIn(tokens, session.username); return true; })
    .catch(() => false)
    .finally(() => { renewing = null; });
  return renewing;
}

// ---------- small helpers ----------

// Text is always set as text, never as HTML, so names typed by users cannot run as code.
function el(tag, props = {}, ...children) {
  const node = Object.assign(document.createElement(tag), props);
  node.append(...children);
  return node;
}

function table(headings, rows, empty) {
  if (!rows.length) return el('p', { textContent: empty });
  return el('div', { className: 'scroll' }, el('table', {},
    el('thead', {}, el('tr', {}, ...headings.map((h) => el('th', { scope: 'col', textContent: h })))),
    el('tbody', {}, ...rows.map((cells) => el('tr', {}, ...cells.map((c) => el('td', {}, c)))))));
}

function button(label, description, onclick) {
  const node = el('button', { type: 'button', textContent: label, onclick });
  node.setAttribute('aria-label', description);
  return node;
}

const money = (amount) => '₹' + Number(amount).toFixed(2);
const day = (offset = 0) => new Date(Date.now() + offset * 864e5).toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
const temple = () => temples.find((t) => String(t.id) === $('temple').value);
const can = (permission) => temple().permissions.includes(permission);
const base = () => '/temples/' + temple().id;
const show = (text) => { $('message').textContent = text; };
const fields = (form) => Object.fromEntries(new FormData(form));
const newKey = () => Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('');

// Runs one user action: clears the old message, blocks a double click and shows any refusal.
async function run(action, control) {
  show('');
  if (control) control.disabled = true;
  try {
    await action();
  } catch (error) {
    show('Error: ' + error.message);
  } finally {
    if (control) control.disabled = false;
  }
}

function onSubmit(id, action) {
  $(id).addEventListener('submit', (event) => {
    event.preventDefault();
    run(() => action(event.target), event.submitter);
  });
}

// ---------- screens ----------

const TABS = [
  { id: 'stock', label: () => 'Items and stock', load: loadStock },
  { id: 'book', label: () => 'Book', load: loadBooking },
  { id: 'orders', label: () => (can('ORDER_VIEW_ALL') ? 'Orders' : 'My orders'), load: loadOrders },
  { id: 'report', label: () => 'Collection report', needs: 'REPORT_VIEW', load: loadReport },
  { id: 'staff', label: () => 'Staff', needs: 'STAFF_MANAGE', load: loadStaff },
];

function showSection(id) {
  for (const section of document.querySelectorAll('main > section')) section.hidden = section.id !== id;
}

// Nothing from the last person or temple may stay on screen while the next one loads.
function clearData() {
  for (const id of ['stockTable', 'bookItems', 'orderTable', 'orderDetail', 'reportTable', 'staffTable']) {
    $(id).replaceChildren();
  }
  lastAttempt = null;
  editing = null;
  orderPage = 1;
}

function showSignIn() {
  keep(null);
  clearData();
  $('account').hidden = $('tabs').hidden = true;
  document.querySelectorAll('form').forEach((form) => form.reset());
  showSection('login');
}

async function enter() {
  temples = await api('GET', '/temples');
  if (!temples.length) throw new Error('No temple is set up yet');
  $('temple').replaceChildren(...temples.map((t) => el('option', { value: t.id, textContent: t.name })));
  // Start at a temple where this person has a job.
  const mine = temples.find((t) => t.roles.length);
  if (mine) $('temple').value = mine.id;
  $('account').hidden = $('tabs').hidden = false;
  await chooseTemple();
}

async function chooseTemple() {
  const roles = temple().roles.map((role) => ROLE_NAMES[role]).join(', ') || 'User';
  $('who').textContent = `${session.username} (${roles})`;
  clearData();
  await openTab('stock');
}

async function openTab(id) {
  const allowed = TABS.filter((tab) => !tab.needs || can(tab.needs));
  $('tabs').replaceChildren(...allowed.map((tab) => {
    const node = el('button', { type: 'button', textContent: tab.label(), onclick: () => run(() => openTab(tab.id)) });
    if (tab.id === id) node.setAttribute('aria-current', 'page');
    return node;
  }));
  showSection(id);
  await allowed.find((tab) => tab.id === id).load();
}

// ---------- items and stock ----------

async function loadStock() {
  const date = $('stockDate').value ||= day(1);
  const [items, stock] = await Promise.all([api('GET', base() + '/items'), api('GET', `${base()}/inventory?date=${date}`)]);
  const byItem = new Map(stock.map((row) => [row.itemId, row]));
  const manage = can('ITEM_MANAGE');
  const rows = items.map((item) => {
    const row = byItem.get(item.id);
    const cells = [item.name, money(item.price), row?.dailyLimit ?? 'No limit', row?.booked ?? 0,
      row?.available ?? 'No limit', item.active ? 'On sale' : 'Not on sale'];
    if (manage) cells.push(button('Edit', 'Edit ' + item.name, () => edit(item, row)));
    return cells;
  });
  const headings = ['Item', 'Price', 'Limit on this date', 'Booked', 'Available', 'Status'];
  $('stockTable').replaceChildren(table(manage ? [...headings, 'Action'] : headings, rows, 'No items yet'));
  $('addForm').hidden = !manage;
  $('editArea').hidden = true;
  editing = null;
}

function edit(item, row) {
  editing = item;
  const form = $('editForm');
  form.elements.name.value = item.name;
  form.elements.price.value = item.price;
  form.elements.dailyLimit.value = item.dailyLimit ?? '';
  form.elements.active.checked = item.active;
  $('limitForm').elements.dateLimit.value = row?.dailyLimit ?? '';
  $('editTitle').textContent = 'Edit ' + item.name;
  $('limitTitle').textContent = `Limit of ${item.name} on ${$('stockDate').value}`;
  $('editArea').hidden = false;
  form.elements.name.focus();
}

onSubmit('editForm', async (form) => {
  const { name, price, dailyLimit } = fields(form);
  const item = editing;
  const change = { name, price: Number(price), active: form.elements.active.checked };
  if (dailyLimit !== '') change.dailyLimit = Number(dailyLimit);
  await api('PATCH', `${base()}/items/${item.id}`, change);
  // An empty box means no limit, which has its own endpoint.
  if (dailyLimit === '' && item.dailyLimit !== null) await api('DELETE', `${base()}/items/${item.id}/daily-limit`);
  await loadStock();
  show('Saved ' + name);
});

onSubmit('limitForm', async (form) => {
  const value = form.elements.dateLimit.value;
  if (value === '') throw new Error('Enter the number of units for this date');
  const name = editing.name;
  await api('PUT', `${base()}/inventory/${editing.id}/${$('stockDate').value}/limit`, { dailyLimit: Number(value) });
  await loadStock();
  show(`Limit set for ${name}`);
});

$('clearDateLimit').onclick = (event) => run(async () => {
  const name = editing.name;
  await api('DELETE', `${base()}/inventory/${editing.id}/${$('stockDate').value}/limit`);
  await loadStock();
  show(`${name} uses its daily limit again`);
}, event.target);

onSubmit('addForm', async (form) => {
  const { name, price, dailyLimit } = fields(form);
  await api('POST', base() + '/items',
    { name, price: Number(price), dailyLimit: dailyLimit === '' ? null : Number(dailyLimit) });
  form.reset();
  await loadStock();
  show('Added ' + name);
});

$('stockDate').onchange = () => run(loadStock);

// ---------- booking ----------

async function loadBooking() {
  const form = $('bookForm');
  const date = form.elements.collectionDate.value ||= day(1);
  form.elements.collectionDate.min = day();
  const others = can('ORDER_BOOK_FOR_OTHERS');
  form.elements.phone.readOnly = !others;
  if (!others) form.elements.phone.value = session.phone;
  form.elements.counterCode.replaceChildren(
    ...temple().counters.map((c) => el('option', { value: c.code, textContent: c.name })));

  const [items, stock] = await Promise.all([api('GET', base() + '/items'), api('GET', `${base()}/inventory?date=${date}`)]);
  const available = new Map(stock.map((row) => [row.itemId, row.available]));
  const rows = items.filter((item) => item.active).map((item) => {
    const quantity = el('input', { type: 'number', min: 0, max: 1000, step: 1, oninput: total });
    quantity.setAttribute('aria-label', 'Quantity of ' + item.name);
    quantity.dataset.item = item.id;
    quantity.dataset.price = item.price;
    return [item.name, money(item.price), available.get(item.id) ?? 'No limit', quantity];
  });
  $('bookItems').replaceChildren(table(['Item', 'Price', 'Available', 'Quantity'], rows, 'Nothing is on sale'));
  total();
}

const quantities = () => [...document.querySelectorAll('#bookItems input')].filter((input) => Number(input.value) > 0);

// Shown for convenience only. The server prices the order itself. Added in paise to avoid rounding drift.
function total() {
  const paise = quantities().reduce((sum, i) => sum + Math.round(i.dataset.price * 100) * Number(i.value), 0);
  $('bookTotal').textContent = 'Total: ' + money(paise / 100);
}

onSubmit('bookForm', async (form) => {
  const { devoteeName, phone, collectionDate, counterCode } = fields(form);
  const lines = quantities().map((i) => ({ itemId: Number(i.dataset.item), quantity: Number(i.value) }));
  if (!lines.length) throw new Error('Enter a quantity for at least one item');
  const order = { devoteeName, phone, collectionDate, counterCode, lines };
  // Trying the same order again sends the same key, so a lost reply cannot book twice.
  const text = JSON.stringify([temple().id, order]);
  if (lastAttempt?.text !== text) lastAttempt = { text, key: newKey() };
  const placed = await api('POST', base() + '/orders', order, { 'Idempotency-Key': lastAttempt.key });
  lastAttempt = null;
  form.elements.devoteeName.value = '';
  if (can('ORDER_BOOK_FOR_OTHERS')) form.elements.phone.value = '';
  await loadBooking();
  show(`Order ${placed.id} placed. Total ${money(placed.total)}`);
});

$('bookForm').elements.collectionDate.onchange = () => run(loadBooking);

// ---------- orders ----------

async function loadOrders() {
  const all = can('ORDER_VIEW_ALL');
  $('ordersTitle').textContent = all ? 'Orders' : 'My orders';
  $('searchPhone').hidden = !all;
  const query = new URLSearchParams({ page: orderPage });
  for (const [key, value] of Object.entries(fields($('searchForm')))) {
    if (value && (all || key !== 'phone')) query.set(key, value);
  }
  const result = await api('GET', `${base()}/orders?${query}`);
  const rows = result.items.map((order) => {
    const actions = el('span', { className: 'row' },
      button('View', 'View order ' + order.id, () => run(() => view(order.id))));
    if (can('ORDER_CANCEL') && order.status === 'CONFIRMED') {
      actions.append(button('Cancel', 'Cancel order ' + order.id, (event) => run(() => cancel(order.id), event.target)));
    }
    return [order.id, order.devoteeName, order.phone, order.collectionDate, order.counterCode, order.status,
      money(order.total), actions];
  });
  $('orderTable').replaceChildren(table(
    ['Order', 'Devotee', 'Mobile', 'Collect on', 'Counter', 'Status', 'Total', 'Action'], rows, 'No orders found'));
  $('orderDetail').replaceChildren();
  $('pageNumber').textContent = 'Page ' + orderPage;
  $('previousPage').disabled = orderPage === 1;
  $('nextPage').disabled = !result.hasNext;
}

async function view(id) {
  const order = await api('GET', `${base()}/orders/${id}`);
  $('orderDetail').replaceChildren(
    el('h3', { textContent: `Order ${order.id} for ${order.devoteeName}` }),
    table(['Item', 'Price', 'Quantity', 'Amount'],
      order.lines.map((l) => [l.itemName, money(l.unitPrice), l.quantity, money(l.lineTotal)]), 'No lines'));
}

async function cancel(id) {
  if (!confirm(`Cancel order ${id}? Its items go back to stock.`)) return;
  await api('POST', `${base()}/orders/${id}/cancel`);
  await loadOrders();
  show(`Order ${id} cancelled`);
}

onSubmit('searchForm', async () => { orderPage = 1; await loadOrders(); });
$('previousPage').onclick = () => run(async () => { orderPage -= 1; await loadOrders(); });
$('nextPage').onclick = () => run(async () => { orderPage += 1; await loadOrders(); });

// ---------- collection report ----------

async function loadReport() {
  const input = $('reportForm').elements.date;
  input.value ||= day();
  const report = await api('GET', `${base()}/reports/collection?date=${input.value}`);
  const rows = report.items.map((line) => [line.itemName, line.units, money(line.amount)]);
  if (rows.length) rows.push([el('strong', { textContent: 'Total' }), '', el('strong', { textContent: money(report.total) })]);
  $('reportTable').replaceChildren(table(['Item', 'Units', 'Amount'], rows, 'No orders were placed on this date'));
}

onSubmit('reportForm', loadReport);

// ---------- staff ----------

async function loadStaff() {
  const staff = await api('GET', base() + '/staff');
  const rows = staff.map((person) => [person.phone, person.fullName ?? '', ROLE_NAMES[person.role],
    button('Remove', `Remove ${ROLE_NAMES[person.role]} from ${person.phone}`,
      (event) => run(() => removeRole(person), event.target))]);
  $('staffTable').replaceChildren(table(['Mobile', 'Name', 'Role', 'Action'], rows, 'No staff yet'));
}

async function removeRole(person) {
  if (!confirm(`Remove ${ROLE_NAMES[person.role]} from ${person.phone}?`)) return;
  await api('DELETE', `${base()}/staff/${person.id}`);
  // Removing your own role changes which screens you have.
  if (person.phone === session.phone) await enter();
  else await loadStaff();
  show('Role removed');
}

onSubmit('staffForm', async (form) => {
  const request = Object.fromEntries(Object.entries(fields(form)).filter(([, value]) => value !== ''));
  await api('POST', base() + '/staff', request);
  form.reset();
  await loadStaff();
  show('Role given');
});

// ---------- sign in, register, sign out ----------

onSubmit('loginForm', async (form) => {
  const { username, password } = fields(form);
  signedIn(await api('POST', '/auth/login', { username, password }), username);
  form.reset();
  await enter();
});

$('sendCode').onclick = (event) => run(async () => {
  const phone = $('registerForm').elements.phone.value;
  await api('POST', '/auth/otp/request', { phone });
  show('Code sent. Enter it below');
}, event.target);

onSubmit('registerForm', async (form) => {
  const request = fields(form);
  signedIn(await api('POST', '/auth/register', request), request.username);
  form.reset();
  await enter();
});

$('showRegister').onclick = () => { show(''); showSection('register'); };
$('showLogin').onclick = () => { show(''); showSection('login'); };

$('signOut').onclick = () => run(async () => {
  const refreshToken = session?.refreshToken;
  showSignIn();
  if (refreshToken) await api('POST', '/auth/logout', { refreshToken });
});

$('temple').onchange = () => run(chooseTemple);

if (session) run(enter);
