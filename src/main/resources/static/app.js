const API = '';
let currentUser = null;
let selectedSuspensePaymentId = null;
let pendingHoldInvoiceId = null;
let lastLedgerClientId = null;
let dashboardTimer = null;
let meta = { settings: {}, lookups: {} };
let cache = { clients: [], invoices: [], users: [] };
let pendingRequests = 0;
let busyButton = null;
let busyClearTimer = null;

function settings() {
  return meta.settings || {};
}

function lookups(type) {
  return (meta.lookups && meta.lookups[type]) || [];
}

function money(val) {
  const n = Number(val || 0);
  const locale = settings().currencyLocale || 'en-IN';
  const symbol = settings().currencySymbol || '';
  return symbol + n.toLocaleString(locale, { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function clientName(clientId) {
  const client = cache.clients.find(c => c.clientId === clientId);
  return client ? `${client.clientCode} - ${client.name}` : (clientId ? `#${clientId}` : 'Unknown');
}

function invoiceLabel(invoiceId) {
  const invoice = cache.invoices.find(i => i.invoiceId === invoiceId);
  return invoice ? invoice.invoiceNumber : (invoiceId ? `#${invoiceId}` : '-');
}

function userName(userId) {
  const user = cache.users.find(u => u.userId === userId);
  return user ? user.fullName : (userId ? `#${userId}` : '-');
}

function roleLabel(role) {
  const match = lookups('ROLE').find(item => item.lookupCode === role);
  return match ? match.lookupLabel : role;
}

function canWrite() {
  return currentUser && currentUser.role !== 'AUDITOR';
}

function isAdmin() {
  return currentUser && currentUser.role === 'FINANCE_ADMIN';
}

function applyRoleUi() {
  const write = canWrite();
  const admin = isAdmin();
  document.querySelectorAll('.write-only').forEach(el => {
    if (el.id === 'suspense-actions') return;
    el.classList.toggle('hidden', !write);
  });
  document.querySelectorAll('.admin-only').forEach(el => el.classList.toggle('hidden', !admin));
  const suspenseActions = document.getElementById('suspense-actions');
  if (suspenseActions) {
    suspenseActions.classList.toggle('hidden', !(write && selectedSuspensePaymentId));
  }
  const banner = document.getElementById('role-banner');
  if (!currentUser) {
    banner.classList.add('hidden');
    return;
  }
  banner.classList.remove('hidden');
  banner.classList.toggle('readonly', currentUser.role === 'AUDITOR');
  if (currentUser.role === 'FINANCE_ADMIN') {
    banner.textContent = 'Signed in as Finance Admin. You can manage periods, staff, approvals, and settings.';
  } else if (currentUser.role === 'AR_CLERK') {
    banner.textContent = 'Signed in as AR Clerk. You can manage clients, invoices, payments, and matching.';
  } else {
    banner.textContent = 'Signed in as Auditor. This workspace is read-only.';
  }
}

async function loginAsPersona(persona) {
  const accounts = {
    admin: 'admin@paymatch.local',
    clerk: 'clerk@paymatch.local',
    auditor: 'auditor@paymatch.local'
  };
  document.getElementById('login-email').value = accounts[persona];
  document.getElementById('login-password').value = 'Password123';
  document.getElementById('login-form').requestSubmit();
}

function showToast(msg, isError = false) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.className = 'toast' + (isError ? ' err' : '');
  el.classList.remove('hidden');
  setTimeout(() => el.classList.add('hidden'), 3200);
}

function beginButtonBusy(btn) {
  if (!btn || btn.disabled) return;
  if (busyButton && busyButton !== btn && document.contains(busyButton)) {
    busyButton.classList.remove('is-busy');
    busyButton.removeAttribute('aria-busy');
  }
  busyButton = btn;
  btn.classList.add('is-busy');
  btn.setAttribute('aria-busy', 'true');
}

function clearBusyButton() {
  if (busyClearTimer) {
    clearTimeout(busyClearTimer);
    busyClearTimer = null;
  }
  if (busyButton && document.contains(busyButton)) {
    busyButton.classList.remove('is-busy');
    busyButton.removeAttribute('aria-busy');
  }
  busyButton = null;
}

function scheduleBusyClear() {
  if (pendingRequests > 0) return;
  if (busyClearTimer) clearTimeout(busyClearTimer);
  busyClearTimer = setTimeout(() => {
    if (pendingRequests === 0) clearBusyButton();
  }, 650);
}

function trackRequestStart() {
  pendingRequests += 1;
}

function trackRequestEnd() {
  pendingRequests = Math.max(0, pendingRequests - 1);
  scheduleBusyClear();
}

async function apiFetch(path, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (currentUser && currentUser.token) {
    headers['X-Auth-Token'] = currentUser.token;
  }
  if (!(options.body instanceof FormData) && options.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }
  trackRequestStart();
  try {
    const res = await fetch(API + path, { ...options, headers });
    const text = await res.text();
    let data = null;
    if (text) {
      try { data = JSON.parse(text); }
      catch (_) { data = { message: text }; }
    }
    if (!res.ok) {
      throw new Error((data && data.message) || `Request failed (${res.status})`);
    }
    return data;
  } finally {
    trackRequestEnd();
  }
}

function formatAgingBucket(key) {
  if (!key) return '';
  if (key === 'CURRENT') return 'CURRENT';
  if (key.endsWith('_PLUS_DAYS')) return key.replace('_PLUS_DAYS', '+ Days');
  const parts = key.split('_');
  if (parts.length === 3 && parts[2] === 'DAYS') return `${parts[0]}-${parts[1]} Days`;
  return key.replaceAll('_', ' ');
}

function badgeClass(status) {
  if (['PAID', 'MATCHED', 'APPROVED', 'OPEN', 'TRUE'].includes(status)) return 'ok';
  if (['PARTIAL', 'PARTIALLY_ALLOCATED', 'PENDING_APPROVAL', 'OVERPAID_TO_CREDIT'].includes(status)) return 'warn';
  if (['ON_HOLD', 'OVERDUE', 'CLOSED', 'REJECTED', 'SUSPENSE', 'FALSE'].includes(status)) return 'err';
  return 'info';
}

function fillSelect(select, items, valueKey, labelFn, includeBlank) {
  const blank = includeBlank ? `<option value="">${includeBlank}</option>` : '';
  select.innerHTML = blank + items.map(item =>
    `<option value="${item[valueKey]}">${labelFn(item)}</option>`).join('');
}

async function loadMeta() {
  meta = await apiFetch('/api/meta');
  const [clients, invoices, users] = await Promise.all([
    apiFetch('/api/clients'),
    apiFetch('/api/invoices'),
    apiFetch('/api/auth/users')
  ]);
  cache.clients = clients;
  cache.invoices = invoices;
  cache.users = users;
  applySettingsToForms();
  populateLookups();
}

function applySettingsToForms() {
  const s = settings();
  document.getElementById('client-terms').value = s.defaultPaymentTermsDays || '';
  document.getElementById('client-limit').value = s.defaultCreditLimit || '';
  document.getElementById('credit-note-title').textContent =
    `Request Credit Note (Auto-approved ≤ ${money(s.creditNoteAutoLimit)})`;
}

function populateLookups() {
  fillSelect(document.getElementById('reg-role'), lookups('ROLE'), 'lookupCode', item => item.lookupLabel);
  fillSelect(document.getElementById('pay-mode'), lookups('PAYMENT_MODE'), 'lookupCode', item => item.lookupLabel);
}

function populateClientDropdowns() {
  const clients = cache.clients;
  fillSelect(document.getElementById('inv-client'), clients, 'clientId', c => `${c.clientCode} - ${c.name}`);
  fillSelect(document.getElementById('pay-client'), clients, 'clientId', c => `${c.clientCode} - ${c.name}`, 'Unknown');
  fillSelect(document.getElementById('apply-credit-client'), clients, 'clientId', c => `${c.clientCode} - ${c.name}`);
  fillSelect(document.getElementById('park-client-id'), clients, 'clientId', c => `${c.clientCode} - ${c.name}`, 'Select client');
  populateOpenInvoiceDropdown('apply-credit-invoice', document.getElementById('apply-credit-client').value);
  populateCreditNoteInvoices();
  populateSuspenseInvoices();
}

function openInvoices(clientId) {
  return cache.invoices.filter(inv =>
    inv.outstandingAmount > 0 && inv.status !== 'DRAFT' && inv.status !== 'CANCELLED'
    && inv.holdStatus !== 'ON_HOLD'
    && (!clientId || String(inv.clientId) === String(clientId)));
}

function populateOpenInvoiceDropdown(selectId, clientId) {
  fillSelect(document.getElementById(selectId), openInvoices(clientId), 'invoiceId',
    inv => `${inv.invoiceNumber} (${money(inv.outstandingAmount)})`);
}

function populateCreditNoteInvoices() {
  fillSelect(document.getElementById('cn-invoice'), openInvoices(), 'invoiceId',
    inv => `${inv.invoiceNumber} — ${clientName(inv.clientId)}`);
}

function populateSuspenseInvoices() {
  fillSelect(document.getElementById('split-invoice-id'), openInvoices(), 'invoiceId',
    inv => `${inv.invoiceNumber} — ${clientName(inv.clientId)} (${money(inv.outstandingAmount)})`);
}

function addInvoiceLine(line = {}) {
  const wrap = document.getElementById('invoice-lines');
  const row = document.createElement('div');
  row.className = 'form-row invoice-line';
  row.innerHTML = `
    <div><label>Line Description</label><input class="line-desc" value="${line.description || ''}" required /></div>
    <div><label>Qty</label><input class="line-qty" type="number" min="1" value="${line.quantity || 1}" required /></div>
    <div><label>Unit Price</label><input class="line-price" type="number" step="0.01" value="${line.unitPrice || ''}" required /></div>
    <div><label>Tax %</label><input class="line-tax" type="number" step="0.01" value="${line.taxRate ?? settings().defaultTaxRate ?? 0}" /></div>
    <div class="align-end"><button type="button" class="btn-danger btn-sm" onclick="this.closest('.invoice-line').remove()">Remove</button></div>`;
  wrap.appendChild(row);
}

function collectInvoiceLines() {
  return [...document.querySelectorAll('#invoice-lines .invoice-line')].map(row => ({
    description: row.querySelector('.line-desc').value,
    quantity: Number(row.querySelector('.line-qty').value),
    unitPrice: Number(row.querySelector('.line-price').value),
    taxRate: Number(row.querySelector('.line-tax').value || 0)
  }));
}

function resetInvoiceForm() {
  document.getElementById('invoice-form').reset();
  document.getElementById('inv-edit-id').value = '';
  document.getElementById('invoice-form-title').textContent = 'Create Itemized Invoice';
  document.getElementById('invoice-submit-btn').textContent = 'Create Invoice';
  document.getElementById('invoice-cancel-edit').classList.add('hidden');
  document.getElementById('inv-post-now').disabled = false;
  document.getElementById('invoice-lines').innerHTML = '';
  addInvoiceLine();
  const today = new Date().toISOString().split('T')[0];
  document.getElementById('inv-date').value = today;
}

async function handleLogin(e) {
  e.preventDefault();
  try {
    const user = await apiFetch('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({
        email: document.getElementById('login-email').value,
        password: document.getElementById('login-password').value
      })
    });
    await enterApp(user);
  } catch (err) {
    const fb = document.getElementById('auth-feedback');
    fb.textContent = err.message;
    fb.className = 'feedback';
    if ((err.message || '').toLowerCase().includes('set your password')) {
      showSetupForm(document.getElementById('login-email').value, true);
      fb.textContent = err.message;
      fb.className = 'feedback';
    }
  }
}

function toggleAuthMode() {
  const setupVisible = !document.getElementById('setup-form').classList.contains('hidden');
  if (setupVisible) showLoginForm();
  else showSetupForm(document.getElementById('login-email').value);
}

function showSetupForm(email, keepFeedback) {
  document.getElementById('login-form').classList.add('hidden');
  document.getElementById('setup-form').classList.remove('hidden');
  document.getElementById('auth-mode-toggle').textContent = 'Back to Sign In';
  if (email) document.getElementById('setup-email').value = email;
  if (!keepFeedback) clearAuthFeedback();
}

function showLoginForm(keepFeedback) {
  document.getElementById('setup-form').classList.add('hidden');
  document.getElementById('login-form').classList.remove('hidden');
  document.getElementById('auth-mode-toggle').textContent = 'First-time staff? Set your password';
  if (!keepFeedback) clearAuthFeedback();
}

async function handleSetPassword(e) {
  e.preventDefault();
  const fb = document.getElementById('auth-feedback');
  try {
    const email = document.getElementById('setup-email').value;
    await apiFetch('/api/auth/set-password', {
      method: 'POST',
      body: JSON.stringify({
        email,
        setupCode: document.getElementById('setup-code').value,
        password: document.getElementById('setup-password').value,
        confirmPassword: document.getElementById('setup-confirm').value
      })
    });
    document.getElementById('setup-form').reset();
    document.getElementById('login-email').value = email;
    document.getElementById('login-password').value = '';
    showLoginForm(true);
    fb.textContent = 'Password saved. You can sign in now.';
    fb.className = 'feedback ok';
  } catch (err) {
    fb.textContent = err.message;
    fb.className = 'feedback';
  }
}

async function handleRegister(e) {
  e.preventDefault();
  try {
    const user = await apiFetch('/api/auth/register', {
      method: 'POST',
      body: JSON.stringify({
        fullName: document.getElementById('reg-name').value,
        email: document.getElementById('reg-email').value,
        role: document.getElementById('reg-role').value
      })
    });
    const box = document.getElementById('staff-setup-box');
    if (user.setupEmailSent) {
      box.innerHTML = `<strong>${user.fullName} created.</strong>\nA setup email was sent to ${user.email} with the setup code and login page link.`;
      showToast(`Setup email sent to ${user.email}`);
    } else {
      box.innerHTML = `<strong>${user.fullName} created, but the setup email could not be sent.</strong>\nUse Resend, or share this setup code only if email is unavailable:\n${user.setupCode || ''}`;
      showToast(`Registered ${user.fullName}, but the setup email failed`, true);
    }
    box.classList.remove('hidden');
    e.target.reset();
    await loadMeta();
    loadPeriodsAndStaff();
  } catch (err) { showToast(err.message, true); }
}

async function resendSetupEmail(userId) {
  try {
    const user = await apiFetch(`/api/auth/users/${userId}/setup-email`, { method: 'POST' });
    const box = document.getElementById('staff-setup-box');
    if (user.setupEmailSent) {
      box.innerHTML = `<strong>Setup email resent to ${user.email}.</strong>\nThe staff user can open the login page from that email and create their password.`;
      box.classList.remove('hidden');
      showToast(`Setup email sent to ${user.email}`);
    } else {
      box.innerHTML = `<strong>Could not send the setup email to ${user.email}.</strong>\nSetup code:\n${user.setupCode || ''}`;
      box.classList.remove('hidden');
      showToast('Setup email failed', true);
    }
  } catch (err) { showToast(err.message, true); }
}

function clearAuthFeedback() {
  const fb = document.getElementById('auth-feedback');
  fb.textContent = '';
  fb.className = 'feedback hidden';
}

function resetWorkspaceState() {
  selectedSuspensePaymentId = null;
  pendingHoldInvoiceId = null;
  lastLedgerClientId = null;
  document.querySelectorAll('form').forEach(form => form.reset());
  ['hold-box', 'reminder-box', 'client-ledger', 'csv-result', 'match-result',
    'ai-remark-output', 'ai-insight-output', 'staff-setup-box', 'toast'].forEach(id => {
    const el = document.getElementById(id);
    if (!el) return;
    el.classList.add('hidden');
    if (id !== 'toast' && id !== 'hold-box') el.innerHTML = '';
  });
  const suspenseSelected = document.getElementById('suspense-selected');
  if (suspenseSelected) {
    suspenseSelected.textContent = 'Select a payment from the left queue to inspect AI match candidates or resolve manually.';
  }
  const aiCandidates = document.getElementById('ai-candidates');
  if (aiCandidates) aiCandidates.innerHTML = '';
  const suspenseActions = document.getElementById('suspense-actions');
  if (suspenseActions) suspenseActions.classList.add('hidden');
  resetInvoiceForm();
}

async function enterApp(user) {
  currentUser = user;
  clearAuthFeedback();
  resetWorkspaceState();
  document.getElementById('user-name').textContent = user.fullName;
  document.getElementById('user-role').textContent = roleLabel(user.role);
  document.getElementById('auth-view').classList.add('hidden');
  document.getElementById('app-shell').classList.remove('hidden');
  const today = new Date().toISOString().split('T')[0];
  document.getElementById('inv-date').value = today;
  document.getElementById('pay-date').value = today;
  await loadMeta();
  document.getElementById('user-role').textContent = roleLabel(user.role);
  applyRoleUi();
  resetInvoiceForm();
  navigate('dashboard');
  startDashboardRefresh();
}

function startDashboardRefresh() {
  if (dashboardTimer) clearInterval(dashboardTimer);
  const seconds = Number(settings().dashboardRefreshSeconds || 30);
  dashboardTimer = setInterval(() => {
    if (!document.getElementById('section-dashboard').classList.contains('hidden')) {
      loadDashboard();
    }
  }, seconds * 1000);
}

async function logout() {
  if (dashboardTimer) clearInterval(dashboardTimer);
  if (currentUser && currentUser.token) {
    trackRequestStart();
    try {
      await fetch('/api/auth/logout', { method: 'POST', headers: { 'X-Auth-Token': currentUser.token } });
    } catch (_) {
    } finally {
      trackRequestEnd();
    }
  }
  currentUser = null;
  resetWorkspaceState();
  showLoginForm();
  document.getElementById('login-password').value = '';
  document.getElementById('role-banner').classList.add('hidden');
  document.getElementById('app-shell').classList.add('hidden');
  document.getElementById('auth-view').classList.remove('hidden');
}

async function downloadAgingCsv() {
  trackRequestStart();
  try {
    const res = await fetch('/api/reports/aging/export-csv', {
      headers: currentUser && currentUser.token ? { 'X-Auth-Token': currentUser.token } : {}
    });
    if (!res.ok) throw new Error(`Export failed (${res.status})`);
    const blob = await res.blob();
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'aging_report.csv';
    a.click();
    URL.revokeObjectURL(url);
    showToast('Aging report downloaded');
  } catch (err) {
    showToast(err.message, true);
  } finally {
    trackRequestEnd();
  }
}

function navigate(section) {
  document.querySelectorAll('.view').forEach(v => v.classList.add('hidden'));
  document.getElementById('section-' + section).classList.remove('hidden');
  document.querySelectorAll('#nav-menu button').forEach(b =>
    b.classList.toggle('active', b.dataset.section === section));
  applyRoleUi();

  if (section === 'dashboard') loadDashboard();
  if (section === 'periods') loadPeriodsAndStaff();
  if (section === 'clients') loadClients();
  if (section === 'invoices') { populateClientDropdowns(); loadInvoices(); }
  if (section === 'credit-notes') { populateClientDropdowns(); loadCreditNotes(); }
  if (section === 'payments') { populateClientDropdowns(); loadPayments(); }
  if (section === 'suspense') { populateClientDropdowns(); loadSuspense(); }
  if (section === 'ai-reports') loadReportsAndAudit();
  if (section === 'settings') loadSettingsPage();
}

async function loadDashboard(showSuccessToast = false) {
  try {
    await loadMeta();
    const [kpi, aging, logs] = await Promise.all([
      apiFetch('/api/reports/dashboard'),
      apiFetch('/api/reports/aging'),
      apiFetch('/api/audit-logs?limit=8')
    ]);
    document.getElementById('kpi-grid').innerHTML = `
      <div class="kpi-card"><div class="kpi-label">Open Receivables</div><div class="kpi-value">${money(kpi.totalOpenReceivables)}</div></div>
      <div class="kpi-card danger"><div class="kpi-label">Overdue Balance</div><div class="kpi-value">${money(kpi.totalOverdue)}</div></div>
      <div class="kpi-card warn"><div class="kpi-label">On-Hold Invoices</div><div class="kpi-value">${kpi.onHoldInvoiceCount}</div></div>
      <div class="kpi-card warn"><div class="kpi-label">Suspense Queue</div><div class="kpi-value">${kpi.suspensePaymentCount} (${money(kpi.suspenseTotalAmount)})</div></div>
      <div class="kpi-card"><div class="kpi-label">Pending Approvals</div><div class="kpi-value">${kpi.pendingCreditNoteApprovals}</div></div>
      <div class="kpi-card"><div class="kpi-label">Active Period</div><div class="kpi-value">${kpi.activePeriodCode} <span class="badge ${badgeClass(kpi.activePeriodStatus)}">${kpi.activePeriodStatus}</span></div></div>
    `;

    const max = Math.max(1, Number(aging.totalOutstanding || 0));
    document.getElementById('dashboard-aging').innerHTML = Object.entries(aging.bucketTotals).map(([k, v]) => {
      const pct = Math.round((Number(v) / max) * 100);
      return `<div class="bar-row"><div class="bar-label"><span>${formatAgingBucket(k)}</span><strong>${money(v)}</strong></div><div class="bar-track"><div class="bar-fill" style="width:${pct}%"></div></div></div>`;
    }).join('');

    document.getElementById('dashboard-audit').innerHTML = logs.length
      ? logs.map(l => `<div class="muted" style="margin-bottom:6px;"><strong>${l.action}</strong> (${l.entityType} ${invoiceLabel(l.entityId) !== `#${l.entityId}` && l.entityType === 'INVOICE' ? invoiceLabel(l.entityId) : '#' + l.entityId}): ${l.details || ''}</div>`).join('')
      : '<div class="muted">No audit events recorded yet.</div>';
    if (showSuccessToast) showToast('Dashboard refreshed');
  } catch (err) { showToast(err.message, true); }
}

async function loadPeriodsAndStaff() {
  try {
    const [periods, users] = await Promise.all([apiFetch('/api/periods'), apiFetch('/api/auth/users')]);
    cache.users = users;
    document.querySelector('#periods-table tbody').innerHTML = periods.map(p => `
      <tr>
        <td><strong>${p.periodCode}</strong></td>
        <td>${p.startDate} to ${p.endDate}</td>
        <td><span class="badge ${badgeClass(p.status)}">${p.status}</span></td>
        <td>${!isAdmin() ? '-' : p.status === 'OPEN'
          ? `<button class="btn-danger btn-sm" onclick="togglePeriod(${p.periodId}, 'close')">Close</button>`
          : `<button class="btn-secondary btn-sm" onclick="togglePeriod(${p.periodId}, 'reopen')">Reopen</button>`}</td>
      </tr>`).join('');

    document.querySelector('#users-table tbody').innerHTML = users.map(u => `
      <tr>
        <td>${u.fullName}</td><td>${u.email}</td><td><span class="badge info">${roleLabel(u.role)}</span></td>
        <td><span class="badge ${u.passwordSet ? 'ok' : 'warn'}">${u.passwordSet ? 'SET' : 'PENDING'}</span></td>
        <td><span class="badge ${badgeClass(String(u.active).toUpperCase())}">${u.active ? 'YES' : 'NO'}</span></td>
        <td>${isAdmin() ? `${!u.passwordSet && u.active ? `<button class="btn-secondary btn-sm" onclick="resendSetupEmail(${u.userId})">Resend Email</button> ` : ''}<button class="btn-secondary btn-sm" onclick="toggleUser(${u.userId}, ${!u.active})">${u.active ? 'Deactivate' : 'Activate'}</button>` : '-'}</td>
      </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}

async function handleCreatePeriod(e) {
  e.preventDefault();
  try {
    await apiFetch('/api/periods', {
      method: 'POST',
      body: JSON.stringify({
        periodCode: document.getElementById('period-code').value,
        startDate: document.getElementById('period-start').value,
        endDate: document.getElementById('period-end').value
      })
    });
    showToast('Accounting period created');
    loadPeriodsAndStaff();
  } catch (err) { showToast(err.message, true); }
}

async function togglePeriod(id, action) {
  try {
    const url = action === 'close' ? `/api/periods/${id}/close` : `/api/periods/${id}/reopen`;
    await apiFetch(url, { method: 'PATCH' });
    showToast(action === 'close' ? 'Period closed' : 'Period reopened');
    loadPeriodsAndStaff();
  } catch (err) { showToast(err.message, true); }
}

async function toggleUser(id, active) {
  try {
    await apiFetch(`/api/auth/users/${id}/status?active=${active}`, { method: 'PATCH' });
    showToast('User status updated');
    loadPeriodsAndStaff();
  } catch (err) { showToast(err.message, true); }
}

async function loadClients() {
  try {
    await loadMeta();
    populateClientDropdowns();
    document.querySelector('#clients-table tbody').innerHTML = cache.clients.map(c => `
      <tr>
        <td><strong>${c.clientCode}</strong></td><td>${c.name}</td>
        <td>Net-${c.paymentTermsDays}</td><td>${money(c.creditLimit)}</td>
        <td><strong>${money(c.onAccountCredit)}</strong></td>
        <td><button class="btn-secondary btn-sm" onclick="loadClientLedger(${c.clientId}, true)">View Ledger</button></td>
      </tr>`).join('');
    if (lastLedgerClientId) {
      await loadClientLedger(lastLedgerClientId);
    }
  } catch (err) { showToast(err.message, true); }
}

async function loadClientLedger(clientId, showSuccessToast = false) {
  try {
    lastLedgerClientId = clientId;
    const ledger = await apiFetch(`/api/clients/${clientId}/ledger`);
    const box = document.getElementById('client-ledger');
    const invoices = (ledger.openInvoices || []).map(inv =>
      `${inv.invoiceNumber}: outstanding ${money(inv.outstandingAmount)} (${inv.status})`).join('<br>') || 'No open invoices';
    box.innerHTML = `<strong>${ledger.clientCode} — ${ledger.name}</strong><br>Billed ${money(ledger.billedTotal)} | Paid ${money(ledger.paidTotal)} | Outstanding ${money(ledger.outstandingTotal)} | Credit ${money(ledger.onAccountCredit)}<br>${invoices}`;
    box.classList.remove('hidden');
    if (showSuccessToast) showToast(`Ledger loaded for ${ledger.clientCode}`);
  } catch (err) { showToast(err.message, true); }
}

async function handleCreateClient(e) {
  e.preventDefault();
  try {
    await apiFetch('/api/clients', {
      method: 'POST',
      body: JSON.stringify({
        clientCode: document.getElementById('client-code').value,
        name: document.getElementById('client-name').value,
        email: document.getElementById('client-email').value,
        phone: document.getElementById('client-phone').value,
        paymentTermsDays: Number(document.getElementById('client-terms').value),
        creditLimit: Number(document.getElementById('client-limit').value)
      })
    });
    showToast('Client onboarded');
    e.target.reset();
    applySettingsToForms();
    loadClients();
  } catch (err) { showToast(err.message, true); }
}

async function handleApplyCredit(e) {
  e.preventDefault();
  try {
    const cId = document.getElementById('apply-credit-client').value;
    const iId = document.getElementById('apply-credit-invoice').value;
    const amt = document.getElementById('apply-credit-amount').value;
    await apiFetch(`/api/suspense/apply-credit?clientId=${cId}&invoiceId=${iId}&amount=${amt}`, { method: 'POST' });
    showToast('On-Account Credit applied to invoice');
    lastLedgerClientId = Number(cId);
    loadClients();
  } catch (err) { showToast(err.message, true); }
}

async function loadInvoices() {
  try {
    cache.invoices = await apiFetch('/api/invoices');
    document.querySelector('#invoices-table tbody').innerHTML = cache.invoices.map(inv => `
      <tr>
        <td><strong>${inv.invoiceNumber}</strong></td>
        <td>${clientName(inv.clientId)}</td>
        <td>${inv.dueDate}</td>
        <td>${money(inv.totalAmount)}</td>
        <td><strong>${money(inv.outstandingAmount)}</strong></td>
        <td><span class="badge ${badgeClass(inv.status)}">${inv.status}</span></td>
        <td><span class="badge ${badgeClass(inv.holdStatus)}">${inv.holdStatus}</span></td>
        <td>
          ${!canWrite() ? '-' : `
          ${inv.status === 'DRAFT' ? `<button class="btn-primary btn-sm" onclick="postInvoice(${inv.invoiceId})">Post</button>
            <button class="btn-secondary btn-sm" onclick="editDraft(${inv.invoiceId})">Edit</button>` : ''}
          ${inv.holdStatus !== 'ON_HOLD' && inv.status !== 'PAID' && inv.status !== 'DRAFT'
            ? `<button class="btn-danger btn-sm" onclick="holdInvoice(${inv.invoiceId})">Hold</button>`
            : inv.holdStatus === 'ON_HOLD' ? `<button class="btn-secondary btn-sm" onclick="releaseHold(${inv.invoiceId})">Release</button>` : ''}
          ${inv.outstandingAmount > 0 && inv.status !== 'DRAFT'
            ? `<button class="btn-secondary btn-sm" onclick="sendReminder(${inv.invoiceId})">Remind</button>` : ''}`}
        </td>
      </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}

async function handleCreateInvoice(e) {
  e.preventDefault();
  const editId = document.getElementById('inv-edit-id').value;
  const payload = {
    clientId: Number(document.getElementById('inv-client').value),
    invoiceDate: document.getElementById('inv-date').value,
    clientPoRef: document.getElementById('inv-po').value,
    tdsExpected: Number(document.getElementById('inv-tds').value || 0),
    postImmediately: document.getElementById('inv-post-now').checked,
    lines: collectInvoiceLines()
  };
  try {
    if (editId) {
      await apiFetch(`/api/invoices/${editId}`, { method: 'PUT', body: JSON.stringify(payload) });
      showToast('Draft invoice updated');
    } else {
      await apiFetch('/api/invoices', { method: 'POST', body: JSON.stringify(payload) });
      showToast('Invoice created');
    }
    resetInvoiceForm();
    loadInvoices();
  } catch (err) { showToast(err.message, true); }
}

async function editDraft(id) {
  try {
    const inv = await apiFetch(`/api/invoices/${id}`);
    document.getElementById('inv-edit-id').value = inv.invoiceId;
    document.getElementById('inv-client').value = inv.clientId;
    document.getElementById('inv-date').value = inv.invoiceDate;
    document.getElementById('inv-po').value = inv.clientPoRef || '';
    document.getElementById('inv-tds').value = inv.tdsExpected || 0;
    document.getElementById('invoice-lines').innerHTML = '';
    (inv.lines || []).forEach(line => addInvoiceLine(line));
    if (!(inv.lines || []).length) addInvoiceLine();
    document.getElementById('invoice-form-title').textContent = `Edit Draft ${inv.invoiceNumber}`;
    document.getElementById('invoice-submit-btn').textContent = 'Save Draft';
    document.getElementById('invoice-cancel-edit').classList.remove('hidden');
    document.getElementById('inv-post-now').checked = false;
    document.getElementById('inv-post-now').disabled = true;
  } catch (err) { showToast(err.message, true); }
}

async function postInvoice(id) {
  try { await apiFetch(`/api/invoices/${id}/post`, { method: 'PATCH' }); showToast('Invoice posted'); loadInvoices(); }
  catch (err) { showToast(err.message, true); }
}

function holdInvoice(id) {
  pendingHoldInvoiceId = id;
  document.getElementById('hold-reason').value = '';
  document.getElementById('hold-box').classList.remove('hidden');
}

async function submitHold(e) {
  e.preventDefault();
  try {
    await apiFetch(`/api/invoices/${pendingHoldInvoiceId}/hold`, {
      method: 'PATCH',
      body: JSON.stringify({ reason: document.getElementById('hold-reason').value })
    });
    showToast('Invoice placed on hold');
    document.getElementById('hold-box').classList.add('hidden');
    loadInvoices();
  } catch (err) { showToast(err.message, true); }
}

async function releaseHold(id) {
  try { await apiFetch(`/api/invoices/${id}/release-hold`, { method: 'PATCH' }); showToast('Hold released'); loadInvoices(); }
  catch (err) { showToast(err.message, true); }
}

async function sendReminder(id) {
  const box = document.getElementById('reminder-box');
  try {
    showToast('Sending reminder email...');
    box.innerHTML = 'Sending reminder email...';
    box.classList.remove('hidden');
    box.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    const r = await apiFetch(`/api/reports/invoices/${id}/reminder`, { method: 'POST' });
    box.innerHTML = `<strong>Reminder emailed to ${r.clientName} (${r.invoiceNumber})</strong>\nFrom: ${r.fromEmail}\nTo: ${r.toEmail}\nStatus: ${r.channelStatus}\n\n${r.message}`;
    box.classList.remove('hidden');
    box.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    showToast(`Reminder sent to ${r.toEmail}`);
  } catch (err) {
    box.classList.add('hidden');
    showToast(err.message, true);
  }
}

async function loadCreditNotes() {
  try {
    cache.invoices = await apiFetch('/api/invoices');
    populateCreditNoteInvoices();
    const notes = await apiFetch('/api/credit-notes');
    document.querySelector('#credit-notes-table tbody').innerHTML = notes.map(cn => `
      <tr>
        <td><strong>${cn.creditNoteNumber}</strong></td><td>${invoiceLabel(cn.invoiceId)}</td>
        <td>${money(cn.amount)}</td><td>${cn.reason}</td>
        <td><span class="badge ${badgeClass(cn.status)}">${cn.status}</span></td>
        <td>${cn.status === 'PENDING_APPROVAL' && isAdmin()
          ? `<button class="btn-primary btn-sm" onclick="decideCreditNote(${cn.creditNoteId}, 'approve')">Approve</button>
             <button class="btn-danger btn-sm" onclick="decideCreditNote(${cn.creditNoteId}, 'reject')">Reject</button>` : '-'}</td>
      </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}

async function handleCreateCreditNote(e) {
  e.preventDefault();
  try {
    const res = await apiFetch('/api/credit-notes', {
      method: 'POST',
      body: JSON.stringify({
        invoiceId: Number(document.getElementById('cn-invoice').value),
        amount: Number(document.getElementById('cn-amount').value),
        reason: document.getElementById('cn-reason').value
      })
    });
    showToast(`Credit Note ${res.creditNoteNumber}: ${res.status}`);
    e.target.reset();
    loadCreditNotes();
  } catch (err) { showToast(err.message, true); }
}

async function decideCreditNote(id, action) {
  try {
    await apiFetch(`/api/credit-notes/${id}/${action}`, { method: 'PATCH' });
    showToast(action === 'approve' ? 'Credit Note approved' : 'Credit Note rejected');
    loadCreditNotes();
  } catch (err) { showToast(err.message, true); }
}

async function loadPayments() {
  try {
    await loadMeta();
    populateClientDropdowns();
    const payments = await apiFetch('/api/payments');
    document.querySelector('#payments-table tbody').innerHTML = payments.map(p => `
      <tr>
        <td><strong>${p.bankReference}</strong></td>
        <td>${clientName(p.clientId)}</td>
        <td>${money(p.amount)}</td><td>${money(p.unallocatedAmount)}</td>
        <td>${p.paymentMode}</td><td>${p.bankRemark || ''}</td>
        <td><span class="badge ${badgeClass(p.matchStatus)}">${p.matchStatus}</span></td>
        <td>${canWrite() && p.unallocatedAmount > 0 ? `<button class="btn-primary btn-sm" onclick="runAutoMatch(${p.paymentId})">Auto-Match</button>` : '-'}</td>
      </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}

async function handleRecordPayment(e) {
  e.preventDefault();
  try {
    const clientVal = document.getElementById('pay-client').value;
    const payment = await apiFetch('/api/payments', {
      method: 'POST',
      body: JSON.stringify({
        bankReference: document.getElementById('pay-ref').value,
        clientId: clientVal ? Number(clientVal) : null,
        paymentDate: document.getElementById('pay-date').value,
        amount: Number(document.getElementById('pay-amount').value),
        tdsDeducted: Number(document.getElementById('pay-tds').value || 0),
        discountTaken: 0,
        paymentMode: document.getElementById('pay-mode').value,
        bankRemark: document.getElementById('pay-remark').value
      })
    });
    if (payment.matchStatus === 'MATCHED') {
      showToast('Payment recorded and matched');
    } else if (payment.matchStatus === 'SUSPENSE') {
      showToast('Payment recorded and sent to suspense');
    } else {
      showToast(`Payment recorded: ${payment.matchStatus}`);
    }
    e.target.reset();
    document.getElementById('pay-date').value = new Date().toISOString().split('T')[0];
    document.getElementById('pay-tds').value = 0;
    loadPayments();
  } catch (err) { showToast(err.message, true); }
}

async function handleCsvImport(e) {
  e.preventDefault();
  const file = document.getElementById('csv-file').files[0];
  if (!file) return;
  const fd = new FormData();
  fd.append('file', file);
  try {
    const summary = await apiFetch('/api/payments/import-csv', { method: 'POST', body: fd });
    const box = document.getElementById('csv-result');
    box.textContent = `Total: ${summary.totalRows} | Matched: ${summary.autoMatched} | Partial/Credit: ${summary.partialOrCredit} | Suspense: ${summary.routedToSuspense} | Rejected: ${summary.rejectedDuplicateOrInvalid}` +
      (summary.errors.length ? '\n' + summary.errors.join('\n') : '');
    box.classList.remove('hidden');
    showToast(`Imported ${summary.totalRows} CSV row(s)`);
    loadPayments();
  } catch (err) { showToast(err.message, true); }
}

async function runAutoMatch(paymentId) {
  try {
    const res = await apiFetch(`/api/reconciliation/payments/${paymentId}`, { method: 'POST' });
    const box = document.getElementById('match-result');
    box.textContent = JSON.stringify(res, null, 2);
    box.classList.remove('hidden');
    showToast(`Reconciliation result: ${res.finalMatchStatus}`);
    loadPayments();
  } catch (err) { showToast(err.message, true); }
}

async function loadSuspense(showSuccessToast = false) {
  try {
    await loadMeta();
    populateClientDropdowns();
    const queue = await apiFetch('/api/suspense');
    document.querySelector('#suspense-table tbody').innerHTML = queue.length
      ? queue.map(p => `
        <tr>
          <td><strong>${p.bankReference}</strong></td>
          <td>${money(p.unallocatedAmount)}</td><td>${p.bankRemark || ''}</td>
          <td><button class="btn-primary btn-sm" onclick="selectSuspense(${p.paymentId}, '${p.bankReference}', ${p.unallocatedAmount})">Review</button></td>
        </tr>`).join('')
      : '<tr><td colspan="4" class="muted">Suspense queue is clear.</td></tr>';
    if (showSuccessToast) showToast('Suspense queue refreshed');
  } catch (err) { showToast(err.message, true); }
}

async function selectSuspense(id, ref, amount) {
  selectedSuspensePaymentId = id;
  document.getElementById('suspense-selected').innerHTML = `Selected <strong>${ref}</strong> — Unallocated: <strong>${money(amount)}</strong>`;
  document.getElementById('split-amount').value = amount;
  document.getElementById('suspense-actions').classList.remove('hidden');
  applyRoleUi();

  try {
    const candidates = await apiFetch(`/api/ai/suspense/${id}/candidates`);
    document.getElementById('ai-candidates').innerHTML = candidates.length
      ? candidates.map(c => `
        <div class="candidate-card">
          <div>
            <strong>${c.invoiceNumber}</strong> — ${money(c.outstandingAmount)}
            <div class="muted">${c.reason}</div>
          </div>
          <div>
            <span class="badge ok">${c.confidencePercent}% Match</span>
            <button class="btn-secondary btn-sm" onclick="document.getElementById('split-invoice-id').value=${c.invoiceId}">Use</button>
          </div>
        </div>`).join('')
      : '<div class="muted" style="margin-top:8px;">No automatic AI candidates found. Choose an invoice below.</div>';
  } catch (err) { showToast(err.message, true); }
}

async function handleManualSplit(e) {
  e.preventDefault();
  try {
    await apiFetch(`/api/suspense/${selectedSuspensePaymentId}/split`, {
      method: 'POST',
      body: JSON.stringify({
        allocations: [{
          invoiceId: Number(document.getElementById('split-invoice-id').value),
          amount: Number(document.getElementById('split-amount').value)
        }]
      })
    });
    showToast('Payment manually linked');
    document.getElementById('suspense-actions').classList.add('hidden');
    loadSuspense();
  } catch (err) { showToast(err.message, true); }
}

async function handleParkCredit() {
  const clientId = document.getElementById('park-client-id').value;
  if (!clientId) return showToast('Select a client first', true);
  try {
    await apiFetch(`/api/suspense/${selectedSuspensePaymentId}/park-credit?clientId=${clientId}`, { method: 'PATCH' });
    showToast('Parked to client On-Account Credit');
    loadSuspense();
  } catch (err) { showToast(err.message, true); }
}

async function handleRefund() {
  try {
    await apiFetch(`/api/suspense/${selectedSuspensePaymentId}/refund`, { method: 'PATCH' });
    showToast('Marked as refunded');
    loadSuspense();
  } catch (err) { showToast(err.message, true); }
}

async function handleParseRemark(e) {
  e.preventDefault();
  try {
    const res = await apiFetch('/api/ai/parse-remark', {
      method: 'POST',
      body: JSON.stringify({ remark: document.getElementById('ai-remark-input').value })
    });
    const box = document.getElementById('ai-remark-output');
    box.textContent = JSON.stringify(res, null, 2);
    box.classList.remove('hidden');
    showToast('Remark parsed');
  } catch (err) { showToast(err.message, true); }
}

async function handleAskInsight(e) {
  e.preventDefault();
  try {
    const res = await apiFetch('/api/ai/insights', {
      method: 'POST',
      body: JSON.stringify({ question: document.getElementById('ai-question-input').value })
    });
    const box = document.getElementById('ai-insight-output');
    box.textContent = `[${res.provider}] ${res.answer}`;
    box.classList.remove('hidden');
    showToast('Insight ready');
  } catch (err) { showToast(err.message, true); }
}

async function loadReportsAndAudit() {
  try {
    await loadMeta();
    const [aging, logs] = await Promise.all([apiFetch('/api/reports/aging'), apiFetch('/api/audit-logs?limit=50')]);
    document.getElementById('aging-buckets').innerHTML = Object.entries(aging.bucketTotals).map(([k, v]) =>
      `<div class="kpi-card"><div class="kpi-label">${formatAgingBucket(k)}</div><div class="kpi-value">${money(v)}</div></div>`).join('');

    document.querySelector('#aging-table tbody').innerHTML = aging.invoices.map(i => `
      <tr>
        <td><strong>${i.invoiceNumber}</strong></td><td>${clientName(i.clientId)}</td><td>${i.dueDate}</td>
        <td>${i.overdueDays}</td><td><span class="badge ${i.overdueDays > settings().agingBucket1Days ? 'err' : i.overdueDays > 0 ? 'warn' : 'ok'}">${formatAgingBucket(i.bucket)}</span></td>
        <td>${money(i.outstandingAmount)}</td>
      </tr>`).join('');

    document.querySelector('#audit-table tbody').innerHTML = logs.map(l => `
      <tr>
        <td>${l.entityType} #${l.entityId}</td><td><strong>${l.action}</strong></td>
        <td>${l.details || ''}</td><td>${userName(l.performedBy)}</td><td>${l.performedAt || ''}</td>
      </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}

async function loadSettingsPage() {
  try {
    await loadMeta();
    const s = settings();
    document.getElementById('set-currency-symbol').value = s.currencySymbol || '';
    document.getElementById('set-currency-locale').value = s.currencyLocale || '';
    document.getElementById('set-terms').value = s.defaultPaymentTermsDays || '';
    document.getElementById('set-credit-limit').value = s.defaultCreditLimit || '';
    document.getElementById('set-tax').value = s.defaultTaxRate || '';
    document.getElementById('set-tolerance').value = s.toleranceAmount || '';
    document.getElementById('set-cn-limit').value = s.creditNoteAutoLimit || '';
    document.getElementById('set-dup-hours').value = s.duplicateWindowHours || '';
    document.getElementById('set-inv-prefix').value = s.invoiceNumberPrefix || '';
    document.getElementById('set-cn-prefix').value = s.creditNoteNumberPrefix || '';
    document.getElementById('set-bucket-1').value = s.agingBucket1Days || '';
    document.getElementById('set-bucket-2').value = s.agingBucket2Days || '';
    document.getElementById('set-refresh').value = s.dashboardRefreshSeconds || '';

    const isAdmin = currentUser && currentUser.role === 'FINANCE_ADMIN';
    document.getElementById('settings-save-btn').disabled = !isAdmin;
    document.getElementById('lookup-add-btn').disabled = !isAdmin;
    document.querySelectorAll('#settings-form input').forEach(input => { input.disabled = !isAdmin; });

    const lookupsAll = await apiFetch('/api/lookups');
    document.querySelector('#lookups-table tbody').innerHTML = lookupsAll
      .filter(item => item.lookupType === 'PAYMENT_MODE')
      .map(item => `
        <tr>
          <td><strong>${item.lookupCode}</strong></td>
          <td>${item.lookupLabel}</td>
          <td><span class="badge ${item.active ? 'ok' : 'err'}">${item.active ? 'YES' : 'NO'}</span></td>
          <td>${isAdmin ? `<button class="btn-secondary btn-sm" onclick="toggleLookup(${item.lookupId}, ${!item.active})">${item.active ? 'Deactivate' : 'Activate'}</button>` : '-'}</td>
        </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}

async function handleSaveSettings(e) {
  e.preventDefault();
  try {
    await apiFetch('/api/settings', {
      method: 'PUT',
      body: JSON.stringify({
        currencySymbol: document.getElementById('set-currency-symbol').value,
        currencyLocale: document.getElementById('set-currency-locale').value,
        defaultPaymentTermsDays: Number(document.getElementById('set-terms').value),
        defaultCreditLimit: Number(document.getElementById('set-credit-limit').value),
        defaultTaxRate: Number(document.getElementById('set-tax').value),
        toleranceAmount: Number(document.getElementById('set-tolerance').value),
        creditNoteAutoLimit: Number(document.getElementById('set-cn-limit').value),
        duplicateWindowHours: Number(document.getElementById('set-dup-hours').value),
        invoiceNumberPrefix: document.getElementById('set-inv-prefix').value,
        creditNoteNumberPrefix: document.getElementById('set-cn-prefix').value,
        agingBucket1Days: Number(document.getElementById('set-bucket-1').value),
        agingBucket2Days: Number(document.getElementById('set-bucket-2').value),
        dashboardRefreshSeconds: Number(document.getElementById('set-refresh').value)
      })
    });
    showToast('Settings saved');
    await loadMeta();
    startDashboardRefresh();
    loadSettingsPage();
  } catch (err) { showToast(err.message, true); }
}

async function handleCreateLookup(e) {
  e.preventDefault();
  try {
    await apiFetch('/api/lookups', {
      method: 'POST',
      body: JSON.stringify({
        lookupType: 'PAYMENT_MODE',
        lookupCode: document.getElementById('lookup-code').value,
        lookupLabel: document.getElementById('lookup-label').value
      })
    });
    showToast('Payment mode added');
    e.target.reset();
    loadSettingsPage();
  } catch (err) { showToast(err.message, true); }
}

async function toggleLookup(id, active) {
  try {
    await apiFetch(`/api/lookups/${id}/status?active=${active}`, { method: 'PATCH' });
    showToast('Payment mode updated');
    loadSettingsPage();
  } catch (err) { showToast(err.message, true); }
}

(function openSetupFromEmailLink() {
  const params = new URLSearchParams(window.location.search);
  if (params.get('setup') === '1') {
    showSetupForm(params.get('email') || '');
  }
})();

document.addEventListener('click', (event) => {
  const btn = event.target.closest('button');
  if (!btn) return;
  beginButtonBusy(btn);
  setTimeout(scheduleBusyClear, 0);
}, true);

document.addEventListener('submit', (event) => {
  const form = event.target;
  if (!(form instanceof HTMLFormElement)) return;
  const btn = form.querySelector('button[type="submit"], button:not([type])');
  if (btn) beginButtonBusy(btn);
  setTimeout(scheduleBusyClear, 0);
}, true);
