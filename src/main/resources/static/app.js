const API = '';
let currentUser = null;
let selectedSuspensePaymentId = null;

function money(val) {
  const n = Number(val || 0);
  return '₹' + n.toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function showToast(msg, isError = false) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.className = 'toast' + (isError ? ' err' : '');
  el.classList.remove('hidden');
  setTimeout(() => el.classList.add('hidden'), 3200);
}

async function apiFetch(path, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (currentUser && currentUser.token) {
    headers['X-Auth-Token'] = currentUser.token;
  }
  if (!(options.body instanceof FormData) && options.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }
  const res = await fetch(API + path, { ...options, headers });
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    throw new Error((data && data.message) || `Request failed (${res.status})`);
  }
  return data;
}

function badgeClass(status) {
  if (['PAID', 'MATCHED', 'APPROVED', 'OPEN', 'TRUE'].includes(status)) return 'ok';
  if (['PARTIAL', 'PARTIALLY_ALLOCATED', 'PENDING_APPROVAL', 'OVERPAID_TO_CREDIT'].includes(status)) return 'warn';
  if (['ON_HOLD', 'OVERDUE', 'CLOSED', 'REJECTED', 'SUSPENSE', 'FALSE'].includes(status)) return 'err';
  return 'info';
}

/* Auth */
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
    enterApp(user);
  } catch (err) {
    const fb = document.getElementById('auth-feedback');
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
        password: document.getElementById('reg-password').value,
        role: document.getElementById('reg-role').value
      })
    });
    showToast(`Registered ${user.fullName} (${user.role})`);
    e.target.reset();
    loadPeriodsAndStaff();
  } catch (err) { showToast(err.message, true); }
}

function enterApp(user) {
  currentUser = user;
  document.getElementById('user-name').textContent = user.fullName;
  document.getElementById('user-role').textContent = user.role;
  document.getElementById('auth-view').classList.add('hidden');
  document.getElementById('app-shell').classList.remove('hidden');
  const today = new Date().toISOString().split('T')[0];
  document.getElementById('inv-date').value = today;
  document.getElementById('pay-date').value = today;
  navigate('dashboard');
}

async function logout() {
  if (currentUser && currentUser.token) {
    try {
      await fetch('/api/auth/logout', { method: 'POST', headers: { 'X-Auth-Token': currentUser.token } });
    } catch (_) {}
  }
  currentUser = null;
  document.getElementById('app-shell').classList.add('hidden');
  document.getElementById('auth-view').classList.remove('hidden');
}

async function downloadAgingCsv() {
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
  } catch (err) {
    showToast(err.message, true);
  }
}

/* Navigation */
function navigate(section) {
  document.querySelectorAll('.view').forEach(v => v.classList.add('hidden'));
  document.getElementById('section-' + section).classList.remove('hidden');
  document.querySelectorAll('#nav-menu button').forEach(b =>
    b.classList.toggle('active', b.dataset.section === section));

  if (section === 'dashboard') loadDashboard();
  if (section === 'periods') loadPeriodsAndStaff();
  if (section === 'clients') loadClients();
  if (section === 'invoices') { populateClientDropdowns(); loadInvoices(); }
  if (section === 'credit-notes') loadCreditNotes();
  if (section === 'payments') { populateClientDropdowns(); loadPayments(); }
  if (section === 'suspense') loadSuspense();
  if (section === 'ai-reports') loadReportsAndAudit();
}

/* Dashboard */
async function loadDashboard() {
  try {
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
      return `<div class="bar-row"><div class="bar-label"><span>${k.replaceAll('_', ' ')}</span><strong>${money(v)}</strong></div><div class="bar-track"><div class="bar-fill" style="width:${pct}%"></div></div></div>`;
    }).join('');

    document.getElementById('dashboard-audit').innerHTML = logs.length
      ? logs.map(l => `<div class="muted" style="margin-bottom:6px;"><strong>${l.action}</strong> (${l.entityType} #${l.entityId}): ${l.details || ''}</div>`).join('')
      : '<div class="muted">No audit events recorded yet.</div>';
  } catch (err) { showToast(err.message, true); }
}

/* Periods & Staff */
async function loadPeriodsAndStaff() {
  try {
    const [periods, users] = await Promise.all([apiFetch('/api/periods'), apiFetch('/api/auth/users')]);
    document.querySelector('#periods-table tbody').innerHTML = periods.map(p => `
      <tr>
        <td><strong>${p.periodCode}</strong></td>
        <td>${p.startDate} to ${p.endDate}</td>
        <td><span class="badge ${badgeClass(p.status)}">${p.status}</span></td>
        <td>${p.status === 'OPEN'
          ? `<button class="btn-danger btn-sm" onclick="togglePeriod(${p.periodId}, 'close')">Close</button>`
          : `<button class="btn-secondary btn-sm" onclick="togglePeriod(${p.periodId}, 'reopen')">Reopen</button>`}</td>
      </tr>`).join('');

    document.querySelector('#users-table tbody').innerHTML = users.map(u => `
      <tr>
        <td>${u.fullName}</td><td>${u.email}</td><td><span class="badge info">${u.role}</span></td>
        <td><span class="badge ${badgeClass(String(u.active).toUpperCase())}">${u.active ? 'YES' : 'NO'}</span></td>
        <td><button class="btn-secondary btn-sm" onclick="toggleUser(${u.userId}, ${!u.active})">${u.active ? 'Deactivate' : 'Activate'}</button></td>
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
    showToast(`Period ${action}d`);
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

/* Clients */
async function populateClientDropdowns() {
  const clients = await apiFetch('/api/clients');
  const invSel = document.getElementById('inv-client');
  const paySel = document.getElementById('pay-client');
  invSel.innerHTML = clients.map(c => `<option value="${c.clientId}">${c.clientCode} - ${c.name}</option>`).join('');
  paySel.innerHTML = '<option value="">-- Unknown --</option>' + invSel.innerHTML;
}

async function loadClients() {
  try {
    const clients = await apiFetch('/api/clients');
    document.querySelector('#clients-table tbody').innerHTML = clients.map(c => `
      <tr>
        <td>${c.clientId}</td><td><strong>${c.clientCode}</strong></td><td>${c.name}</td>
        <td>Net-${c.paymentTermsDays}</td><td>${money(c.creditLimit)}</td>
        <td><strong>${money(c.onAccountCredit)}</strong></td>
        <td><button class="btn-secondary btn-sm" onclick="loadClientLedger(${c.clientId})">View Ledger</button></td>
      </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}

async function loadClientLedger(clientId) {
  try {
    const ledger = await apiFetch(`/api/clients/${clientId}/ledger`);
    const box = document.getElementById('client-ledger');
    const invoices = (ledger.openInvoices || []).map(inv =>
      `${inv.invoiceNumber}: outstanding ${money(inv.outstandingAmount)} (${inv.status})`).join('<br>') || 'No open invoices';
    box.innerHTML = `<strong>${ledger.clientCode} — ${ledger.name}</strong><br>
      Billed ${money(ledger.billedTotal)} | Paid ${money(ledger.paidTotal)} | Outstanding ${money(ledger.outstandingTotal)} | Credit ${money(ledger.onAccountCredit)}<br>${invoices}`;
    box.classList.remove('hidden');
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
    loadClients();
  } catch (err) { showToast(err.message, true); }
}

/* Invoices */
async function loadInvoices() {
  try {
    const invoices = await apiFetch('/api/invoices');
    document.querySelector('#invoices-table tbody').innerHTML = invoices.map(inv => `
      <tr>
        <td>${inv.invoiceId}</td>
        <td><strong>${inv.invoiceNumber}</strong></td>
        <td>#${inv.clientId}</td>
        <td>${inv.dueDate}</td>
        <td>${money(inv.totalAmount)}</td>
        <td><strong>${money(inv.outstandingAmount)}</strong></td>
        <td><span class="badge ${badgeClass(inv.status)}">${inv.status}</span></td>
        <td><span class="badge ${badgeClass(inv.holdStatus)}">${inv.holdStatus}</span></td>
        <td>
          ${inv.status === 'DRAFT' ? `<button class="btn-primary btn-sm" onclick="postInvoice(${inv.invoiceId})">Post</button>
            <button class="btn-secondary btn-sm" onclick="editDraft(${inv.invoiceId})">Edit</button>` : ''}
          ${inv.holdStatus !== 'ON_HOLD' && inv.status !== 'PAID'
            ? `<button class="btn-danger btn-sm" onclick="holdInvoice(${inv.invoiceId})">Hold</button>`
            : inv.holdStatus === 'ON_HOLD' ? `<button class="btn-secondary btn-sm" onclick="releaseHold(${inv.invoiceId})">Release</button>` : ''}
          ${inv.outstandingAmount > 0 && inv.status !== 'DRAFT'
            ? `<button class="btn-secondary btn-sm" onclick="sendReminder(${inv.invoiceId})">Remind</button>` : ''}
        </td>
      </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}

async function handleCreateInvoice(e) {
  e.preventDefault();
  try {
    await apiFetch('/api/invoices', {
      method: 'POST',
      body: JSON.stringify({
        clientId: Number(document.getElementById('inv-client').value),
        invoiceDate: document.getElementById('inv-date').value,
        clientPoRef: document.getElementById('inv-po').value,
        tdsExpected: Number(document.getElementById('inv-tds').value || 0),
        postImmediately: document.getElementById('inv-post-now').checked,
        lines: [{
          description: document.getElementById('inv-desc').value,
          quantity: Number(document.getElementById('inv-qty').value),
          unitPrice: Number(document.getElementById('inv-price').value),
          taxRate: Number(document.getElementById('inv-tax').value || 0)
        }]
      })
    });
    showToast('Invoice created');
    loadInvoices();
  } catch (err) { showToast(err.message, true); }
}

async function editDraft(id) {
  const description = prompt('Updated line description:');
  if (!description) return;
  const unitPrice = prompt('Updated unit price:');
  if (!unitPrice) return;
  try {
    await apiFetch(`/api/invoices/${id}`, {
      method: 'PUT',
      body: JSON.stringify({
        invoiceDate: document.getElementById('inv-date').value,
        clientPoRef: document.getElementById('inv-po').value,
        tdsExpected: 0,
        lines: [{ description, quantity: 1, unitPrice: Number(unitPrice), taxRate: 18 }]
      })
    });
    showToast('Draft invoice updated');
    loadInvoices();
  } catch (err) { showToast(err.message, true); }
}
async function postInvoice(id) {
  try { await apiFetch(`/api/invoices/${id}/post`, { method: 'PATCH' }); showToast('Invoice posted'); loadInvoices(); }
  catch (err) { showToast(err.message, true); }
}
async function holdInvoice(id) {
  const reason = prompt('Enter dispute/hold reason:', 'Disputed line item');
  if (!reason) return;
  try {
    await apiFetch(`/api/invoices/${id}/hold`, { method: 'PATCH', body: JSON.stringify({ reason }) });
    showToast('Invoice placed ON_HOLD'); loadInvoices();
  } catch (err) { showToast(err.message, true); }
}
async function releaseHold(id) {
  try { await apiFetch(`/api/invoices/${id}/release-hold`, { method: 'PATCH' }); showToast('Hold released'); loadInvoices(); }
  catch (err) { showToast(err.message, true); }
}
async function sendReminder(id) {
  try {
    const r = await apiFetch(`/api/reports/invoices/${id}/reminder`, { method: 'POST' });
    const box = document.getElementById('reminder-box');
    box.innerHTML = `<strong>Reminder Prepared for ${r.clientName} (${r.invoiceNumber})</strong>\n${r.message}\n\n<a href="${r.whatsappLink}" target="_blank">Open WhatsApp Share Link</a> | Email Status: ${r.channelStatus}`;
    box.classList.remove('hidden');
  } catch (err) { showToast(err.message, true); }
}

/* Credit Notes */
async function loadCreditNotes() {
  try {
    const notes = await apiFetch('/api/credit-notes');
    document.querySelector('#credit-notes-table tbody').innerHTML = notes.map(cn => `
      <tr>
        <td><strong>${cn.creditNoteNumber}</strong></td><td>#${cn.invoiceId}</td>
        <td>${money(cn.amount)}</td><td>${cn.reason}</td>
        <td><span class="badge ${badgeClass(cn.status)}">${cn.status}</span></td>
        <td>${cn.status === 'PENDING_APPROVAL'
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
    loadCreditNotes();
  } catch (err) { showToast(err.message, true); }
}

async function decideCreditNote(id, action) {
  try {
    await apiFetch(`/api/credit-notes/${id}/${action}`, { method: 'PATCH' });
    showToast(`Credit Note ${action}d`);
    loadCreditNotes();
  } catch (err) { showToast(err.message, true); }
}

/* Payments */
async function loadPayments() {
  try {
    const payments = await apiFetch('/api/payments');
    document.querySelector('#payments-table tbody').innerHTML = payments.map(p => `
      <tr>
        <td>${p.paymentId}</td><td><strong>${p.bankReference}</strong></td>
        <td>${p.clientId ? '#' + p.clientId : '<em>Unknown</em>'}</td>
        <td>${money(p.amount)}</td><td>${money(p.unallocatedAmount)}</td>
        <td>${p.paymentMode}</td><td>${p.bankRemark || ''}</td>
        <td><span class="badge ${badgeClass(p.matchStatus)}">${p.matchStatus}</span></td>
        <td>${p.unallocatedAmount > 0 ? `<button class="btn-primary btn-sm" onclick="runAutoMatch(${p.paymentId})">Auto-Match</button>` : '-'}</td>
      </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}

async function handleRecordPayment(e) {
  e.preventDefault();
  try {
    const clientVal = document.getElementById('pay-client').value;
    await apiFetch('/api/payments', {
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
    showToast('Payment recorded and auto-matched');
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

/* Suspense Workbench */
async function loadSuspense() {
  try {
    const queue = await apiFetch('/api/suspense');
    document.querySelector('#suspense-table tbody').innerHTML = queue.length
      ? queue.map(p => `
        <tr>
          <td>${p.paymentId}</td><td><strong>${p.bankReference}</strong></td>
          <td>${money(p.unallocatedAmount)}</td><td>${p.bankRemark || ''}</td>
          <td><button class="btn-primary btn-sm" onclick="selectSuspense(${p.paymentId}, '${p.bankReference}', ${p.unallocatedAmount})">Review</button></td>
        </tr>`).join('')
      : '<tr><td colspan="5" class="muted">Suspense queue is clear!</td></tr>';
  } catch (err) { showToast(err.message, true); }
}

async function selectSuspense(id, ref, amount) {
  selectedSuspensePaymentId = id;
  document.getElementById('suspense-selected').innerHTML = `Selected <strong>#${id} (${ref})</strong> — Unallocated: <strong>${money(amount)}</strong>`;
  document.getElementById('split-amount').value = amount;
  document.getElementById('suspense-actions').classList.remove('hidden');

  try {
    const candidates = await apiFetch(`/api/ai/suspense/${id}/candidates`);
    document.getElementById('ai-candidates').innerHTML = candidates.length
      ? candidates.map(c => `
        <div class="candidate-card">
          <div>
            <strong>${c.invoiceNumber}</strong> (#${c.invoiceId}) — ${money(c.outstandingAmount)}
            <div class="muted">${c.reason}</div>
          </div>
          <div>
            <span class="badge ok">${c.confidencePercent}% Match</span>
            <button class="btn-secondary btn-sm" onclick="document.getElementById('split-invoice-id').value=${c.invoiceId}">Use</button>
          </div>
        </div>`).join('')
      : '<div class="muted" style="margin-top:8px;">No automatic AI candidates found. Enter an Invoice ID manually below.</div>';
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
  if (!clientId) return showToast('Enter a Client ID first', true);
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

/* AI & Reports */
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
  } catch (err) { showToast(err.message, true); }
}

async function loadReportsAndAudit() {
  try {
    const [aging, logs] = await Promise.all([apiFetch('/api/reports/aging'), apiFetch('/api/audit-logs?limit=50')]);
    document.getElementById('aging-buckets').innerHTML = Object.entries(aging.bucketTotals).map(([k, v]) =>
      `<div class="kpi-card"><div class="kpi-label">${k.replaceAll('_', ' ')}</div><div class="kpi-value">${money(v)}</div></div>`).join('');

    document.querySelector('#aging-table tbody').innerHTML = aging.invoices.map(i => `
      <tr>
        <td><strong>${i.invoiceNumber}</strong></td><td>#${i.clientId}</td><td>${i.dueDate}</td>
        <td>${i.overdueDays}</td><td><span class="badge ${i.overdueDays > 30 ? 'err' : i.overdueDays > 0 ? 'warn' : 'ok'}">${i.bucket}</span></td>
        <td>${money(i.outstandingAmount)}</td>
      </tr>`).join('');

    document.querySelector('#audit-table tbody').innerHTML = logs.map(l => `
      <tr>
        <td>${l.logId}</td><td>${l.entityType} #${l.entityId}</td><td><strong>${l.action}</strong></td>
        <td>${l.details || ''}</td><td>#${l.performedBy || '-'}</td><td>${l.performedAt || ''}</td>
      </tr>`).join('');
  } catch (err) { showToast(err.message, true); }
}
