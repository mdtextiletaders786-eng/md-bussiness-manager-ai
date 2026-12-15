import {
  extractGoogleOAuthTokens,
  getGoogleRedirectResultDesktop,
  observeAuthState,
  resetPasswordDesktop,
  signInWithEmailDesktop,
  signInWithGoogleDesktop,
  signInWithGoogleRedirectDesktop,
  signInWithGoogleTokensDesktop,
  signOutDesktop,
  signUpWithEmailDesktop
} from './firebase.js';
import {
  computeDashboardSummary,
  computeLineItem,
  computeProfitLossReport,
  escapeHtml,
  formatInr,
  fromInputDateValue,
  round2,
  toInputDateValue
} from './accounting.js';
import { t } from './i18n.js';
import { renderThemedInvoiceHtml } from './invoicePreview.js';
import {
  LOCAL_PC_UID,
  addBankAccount,
  adjustStock,
  buildBackupJson,
  cancelInvoiceAtomic,
  createBusiness,
  deleteInvoiceAtomic,
  deletePartyWithSafeguard,
  deleteProduct,
  ensureUserProfile,
  observeBankAccounts,
  observeBusinesses,
  observeExpenses,
  observeInvoices,
  observeParties,
  observeProducts,
  observeStockMovements,
  observeTransactions,
  observeUserProfile,
  recordCashBankTransfer,
  recordExpense,
  recordPaymentOrReceipt,
  restoreBusinessFromBackupJson,
  saveInvoiceAtomic,
  saveParty,
  saveProduct,
  switchActiveBusiness,
  updateBusinessProfile,
  updateInvoiceAtomic,
  updateInvoiceSettings,
  updateLanguagePreference
} from './dataClient.js';

const root = document.getElementById('app');
const MODE_KEY = 'md_desktop_mode';
const IS_OAUTH_BRIDGE = typeof window !== 'undefined' && window.location.search.includes('desktop_oauth=1');

function getStoredMode() {
  try { return localStorage.getItem(MODE_KEY) || ''; } catch (_) { return ''; }
}
function setStoredMode(mode) {
  try {
    if (mode) localStorage.setItem(MODE_KEY, mode);
    else localStorage.removeItem(MODE_KEY);
  } catch (_) {}
}
function buildLocalPcUser() {
  return {
    uid: LOCAL_PC_UID,
    displayName: 'Business Owner',
    email: 'Offline PC Vault'
  };
}

function formatAuthError(err) {
  const code = err?.code || '';
  const msg = err?.message || '';
  if (code === 'auth/operation-not-allowed' || msg.includes('operation-not-allowed')) {
    return 'Email & Password login is not enabled on this server. Please click "Continue Offline on This PC" or "Continue with Google".';
  }
  if (code === 'auth/popup-closed-by-user' || code === 'auth/cancelled-popup-request') {
    return 'Google sign-in popup was closed. Please try again or use Offline PC mode.';
  }
  if (code === 'auth/unauthorized-domain') {
    return 'This address is not authorized for cloud login. Please use "Continue Offline on This PC".';
  }
  if (code === 'auth/network-request-failed') {
    return 'Network error while connecting to Google. Check internet or use "Continue Offline on This PC".';
  }
  return msg || 'Sign-in failed. You can use Offline PC mode anytime.';
}

const state = {
  authLoading: !IS_OAUTH_BRIDGE && getStoredMode() !== 'local',
  localModeSelected: getStoredMode() === 'local',
  oauthWaitingBrowser: false,
  bridgeStatus: 'ready',
  bridgeMessage: '',
  user: getStoredMode() === 'local' ? buildLocalPcUser() : null,
  profile: null,
  businesses: [],
  activeBizId: '',
  bankAccounts: [],
  parties: [],
  products: [],
  invoices: [],
  transactions: [],
  stockMovements: [],
  expenses: [],
  lang: 'en',
  route: 'dashboard',
  sidebarOpen: false,
  authTab: 'google',
  authMode: 'signin',
  authError: '',
  authBusy: false,
  partyFilter: 'ALL',
  partySearch: '',
  selectedPartyId: '',
  stockSearch: '',
  selectedInvoiceId: '',
  invoiceTypeFilter: 'ALL',
  modal: null,
  toast: ''
};

let unsubUser = [];
let unsubBizData = [];
let toastTimer = null;

function showToast(msg) {
  state.toast = msg;
  render();
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    state.toast = '';
    render();
  }, 3400);
}

function clearSubs(arr) {
  arr.forEach((fn) => { try { fn(); } catch (_) {} });
  arr.length = 0;
}

function getActiveBusiness() {
  return state.businesses.find((b) => b.id === state.activeBizId) || state.businesses[0] || null;
}

function subscribeBusinessCollections(uid, bizId) {
  clearSubs(unsubBizData);
  if (!uid || !bizId) return;
  const onErr = (e) => showToast(e?.message || 'Sync error');
  unsubBizData.push(
    observeBankAccounts(uid, bizId, (d) => { state.bankAccounts = d; render(); }, onErr),
    observeParties(uid, bizId, (d) => { state.parties = d; render(); }, onErr),
    observeProducts(uid, bizId, (d) => { state.products = d; render(); }, onErr),
    observeInvoices(uid, bizId, (d) => { state.invoices = d; render(); }, onErr),
    observeTransactions(uid, bizId, (d) => { state.transactions = d; render(); }, onErr),
    observeStockMovements(uid, bizId, (d) => { state.stockMovements = d; render(); }, onErr),
    observeExpenses(uid, bizId, (d) => { state.expenses = d; render(); }, onErr)
  );
}

async function initUserSession(user) {
  clearSubs(unsubUser);
  clearSubs(unsubBizData);
  if (!user) {
    state.profile = null;
    state.businesses = [];
    state.activeBizId = '';
    state.bankAccounts = [];
    state.parties = [];
    state.products = [];
    state.invoices = [];
    state.transactions = [];
    state.stockMovements = [];
    state.expenses = [];
    render();
    return;
  }

  try {
    const prof = await ensureUserProfile(user.uid, user.displayName || user.email || 'Business Owner', user.email || '');
    state.profile = prof;
    state.lang = prof.preferredLanguage === 'hi' ? 'hi' : 'en';
    if (prof.activeBusinessId) state.activeBizId = prof.activeBusinessId;
  } catch (e) {
    showToast(e?.message || 'Failed loading profile');
  }

  unsubUser.push(
    observeUserProfile(user.uid, (prof) => {
      if (!prof) return;
      state.profile = prof;
      state.lang = prof.preferredLanguage === 'hi' ? 'hi' : 'en';
      if (prof.activeBusinessId && prof.activeBusinessId !== state.activeBizId) {
        state.activeBizId = prof.activeBusinessId;
        subscribeBusinessCollections(user.uid, state.activeBizId);
      }
      render();
    }),
    observeBusinesses(user.uid, (list) => {
      state.businesses = list;
      const targetId = state.profile?.activeBusinessId && list.some((b) => b.id === state.profile.activeBusinessId)
        ? state.profile.activeBusinessId
        : (list[0]?.id || '');
      if (targetId && targetId !== state.activeBizId) {
        state.activeBizId = targetId;
        subscribeBusinessCollections(user.uid, targetId);
      }
      render();
    })
  );
}

async function sendBridgeTokensToDesktop(result) {
  const tokens = extractGoogleOAuthTokens(result);
  if (!tokens.idToken && !tokens.accessToken) {
    throw new Error('Could not read Google login token. Please try again.');
  }
  const res = await fetch('/__oauth_callback', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(tokens)
  });
  if (!res.ok) throw new Error('Desktop app did not respond.');
  state.bridgeStatus = 'done';
  state.bridgeMessage = 'Login successful! Ab aap yeh browser tab band karke MD Business Manager app par wapas ja sakte hain.';
  render();
}

if (IS_OAUTH_BRIDGE) {
  (async () => {
    try {
      const redir = await getGoogleRedirectResultDesktop();
      if (redir) {
        await sendBridgeTokensToDesktop(redir);
        return;
      }
    } catch (e) {
      state.bridgeStatus = 'error';
      state.bridgeMessage = formatAuthError(e);
      render();
    }
  })();
} else {
  if (typeof window !== 'undefined' && window.mdDesktop?.onGoogleSignInResult) {
    window.mdDesktop.onGoogleSignInResult(async (payload) => {
      state.oauthWaitingBrowser = false;
      if (payload?.error) {
        state.authBusy = false;
        state.authError = payload.error;
        render();
        return;
      }
      if (payload?.idToken || payload?.accessToken) {
        try {
          setStoredMode('cloud');
          state.localModeSelected = false;
          await signInWithGoogleTokensDesktop(payload.idToken, payload.accessToken);
        } catch (err) {
          state.authBusy = false;
          state.authError = formatAuthError(err);
          render();
        }
      }
    });
  }

  if (state.localModeSelected && state.user) {
    initUserSession(state.user);
  }

  observeAuthState((user) => {
    if (user) {
      state.authLoading = false;
      state.localModeSelected = false;
      setStoredMode('cloud');
      state.user = user;
      state.authError = '';
      state.authBusy = false;
      state.oauthWaitingBrowser = false;
      initUserSession(user);
      render();
      return;
    }
    if (state.localModeSelected) {
      state.authLoading = false;
      if (!state.user || state.user.uid !== LOCAL_PC_UID) {
        state.user = buildLocalPcUser();
        initUserSession(state.user);
      }
      render();
      return;
    }
    state.authLoading = false;
    state.user = null;
    state.authError = '';
    state.authBusy = false;
    initUserSession(null);
    render();
  });
}

async function compressImageToBase64(file, maxWidth = 480) {
  const dataUrl = await new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = reject;
    reader.readAsDataURL(file);
  });
  const img = await new Promise((resolve, reject) => {
    const el = new Image();
    el.onload = () => resolve(el);
    el.onerror = reject;
    el.src = dataUrl;
  });
  const scale = Math.min(1, maxWidth / Math.max(1, img.width));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(img.width * scale);
  canvas.height = Math.round(img.height * scale);
  const ctx = canvas.getContext('2d');
  ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
  const out = canvas.toDataURL('image/png', 0.85);
  return out.replace(/^data:image\/\w+;base64,/, '');
}

function renderOAuthBridgeScreen() {
  return `
    <div class="auth-wrapper">
      <div class="auth-card" style="text-align:center;">
        <div style="display:flex;justify-content:center;align-items:center;gap:10px;margin-bottom:14px;">
          <div class="brand-badge">MD</div>
          <div style="text-align:left;">
            <div style="font-weight:800;font-size:17px;color:#0f274d;">MD Business Manager</div>
            <div style="font-size:11.5px;color:#64748b;">Desktop Google Sign-In</div>
          </div>
        </div>
        ${state.bridgeStatus === 'done' ? `
          <div style="background:#ecfdf5;color:#065f46;border:1px solid #a7f3d0;padding:14px;border-radius:12px;font-size:14px;font-weight:600;">
            ${escapeHtml(state.bridgeMessage)}
          </div>
        ` : `
          <p style="font-size:13.5px;color:#475569;margin:0 0 16px;">
            Apne Google Account se login complete karne ke liye neeche button par click karein:
          </p>
          <button class="btn btn-primary" id="btn-bridge-google" style="width:100%;height:46px;font-size:15px;" ${state.bridgeStatus === 'busy' ? 'disabled' : ''}>
            ${state.bridgeStatus === 'busy' ? 'Opening Google...' : 'Sign in with Google'}
          </button>
          ${state.bridgeMessage ? `
            <div style="margin-top:12px;background:#fef2f2;color:#b91c1c;border:1px solid #fecaca;padding:10px;border-radius:10px;font-size:12.5px;">
              ${escapeHtml(state.bridgeMessage)}
            </div>
          ` : ''}
        `}
      </div>
    </div>
  `;
}

function renderAuthScreen() {
  const tr = t(state.lang);
  return `
    <div class="auth-wrapper">
      <div class="auth-card">
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:14px;">
          <div style="display:flex;align-items:center;gap:10px;">
            <div class="brand-badge">MD</div>
            <div>
              <div style="font-weight:800;font-size:17px;color:#0f274d;">${escapeHtml(tr.appTitle)}</div>
              <div style="font-size:11.5px;color:#64748b;">Windows 10 / 11 Desktop</div>
            </div>
          </div>
          <button class="btn btn-outline btn-sm" id="btn-auth-lang">${state.lang === 'hi' ? 'EN' : 'हिंदी'}</button>
        </div>

        <p style="font-size:13px;color:#475569;margin:0 0 14px;">${escapeHtml(tr.tagline)}</p>

        <div style="background:#f0fdf4;border:1px solid #bbf7d0;padding:12px;border-radius:12px;margin-bottom:14px;">
          <button class="btn btn-primary" style="width:100%;height:46px;font-size:14.5px;background:#15803d;border-color:#15803d;" id="btn-offline-pc">
            Use Offline on This Computer (No Login)
          </button>
          <div style="font-size:11.5px;color:#166534;margin-top:7px;">
            Data sirf aapke computer ke safe folder me save hoga — bina internet aur bina login ke turant chalega.
          </div>
        </div>

        <div style="text-align:center;font-size:11.5px;color:#94a3b8;font-weight:700;margin:8px 0 10px;">OR CLOUD ACCOUNT SYNC</div>

        <div class="auth-tabs">
          <button id="tab-auth-google" class="${state.authTab === 'google' ? 'active' : ''}">Google Account</button>
          <button id="tab-auth-email" class="${state.authTab === 'email' ? 'active' : ''}">Email &amp; Password</button>
        </div>

        ${state.authTab === 'google' ? `
          <div style="display:flex;flex-direction:column;gap:10px;">
            <button class="btn btn-primary" style="width:100%;height:46px;font-size:14.5px;" id="btn-google-signin" ${state.authBusy ? 'disabled' : ''}>
              ${state.authBusy ? 'Complete login in Browser...' : 'Continue with Google'}
            </button>
            ${state.oauthWaitingBrowser ? `
              <button class="btn btn-outline btn-sm" id="btn-cancel-google">Cancel Google Sign-In</button>
              <div style="font-size:12px;color:#1d4ed8;background:#eff6ff;border:1px solid #bfdbfe;padding:9px;border-radius:10px;">
                Chrome/Edge browser khula hai — wahan Google login complete karein, app apne aap khul jayega.
              </div>
            ` : `
              <div style="font-size:12px;color:#64748b;background:#f8fafc;border:1px solid #e2e8f0;padding:10px;border-radius:10px;">
                Opens your Windows browser (Chrome/Edge) safely for Google Sign-In to sync cloud data.
              </div>
            `}
          </div>
        ` : `
          <form id="email-auth-form" style="display:flex;flex-direction:column;gap:10px;">
            ${state.authMode === 'signup' ? `
              <div class="form-field">
                <label>Full Name</label>
                <input class="input" id="auth-name" placeholder="Your Name" required />
              </div>
            ` : ''}
            <div class="form-field">
              <label>Email Address</label>
              <input class="input" id="auth-email" type="email" placeholder="you@example.com" required />
            </div>
            <div class="form-field">
              <label>Password</label>
              <input class="input" id="auth-password" type="password" placeholder="Minimum 6 characters" required />
            </div>
            <button class="btn btn-primary" type="submit" style="width:100%;height:44px;" ${state.authBusy ? 'disabled' : ''}>
              ${state.authBusy ? 'Please wait...' : (state.authMode === 'signup' ? 'Create Account' : 'Sign In')}
            </button>
            <div style="display:flex;justify-content:space-between;font-size:12px;">
              <a href="#" id="link-toggle-authmode" style="color:#2563eb;font-weight:600;text-decoration:none;">
                ${state.authMode === 'signup' ? 'Already have an account? Sign In' : 'New user? Create Account'}
              </a>
              <a href="#" id="link-forgot-pwd" style="color:#64748b;text-decoration:none;">Forgot Password?</a>
            </div>
          </form>
        `}

        ${state.authError ? `
          <div style="margin-top:12px;background:#fef2f2;color:#b91c1c;border:1px solid #fecaca;padding:10px;border-radius:10px;font-size:12.5px;">
            <div>${escapeHtml(state.authError)}</div>
            <button class="btn btn-primary btn-sm" id="btn-error-offline-pc" style="margin-top:8px;width:100%;background:#15803d;border-color:#15803d;">
              Open Offline PC Mode Now (No Login)
            </button>
          </div>
        ` : ''}
      </div>
    </div>
  `;
}

function renderBusinessSetupScreen(isSecondary = false) {
  return `
    <div class="auth-wrapper">
      <div class="auth-card" style="max-width:560px;">
        <h2 style="margin:0 0 6px;color:#0f274d;">${isSecondary ? 'Add New Business' : 'Set Up Your Business'}</h2>
        <p style="margin:0 0 16px;font-size:13px;color:#64748b;">Each business maintains isolated stock, parties, bills &amp; accounts synced across Android and Windows.</p>
        <form id="biz-setup-form" class="form-grid">
          <div class="form-field col-span-2">
            <label>Business Name *</label>
            <input class="input" name="name" required placeholder="e.g. MD Textile Trader" />
          </div>
          <div class="form-field">
            <label>Business Type</label>
            <input class="input" name="businessType" value="Wholesale & Retail" />
          </div>
          <div class="form-field">
            <label>GSTIN (Optional)</label>
            <input class="input" name="gstin" placeholder="29ABCDE1234F1Z5" />
          </div>
          <div class="form-field">
            <label>Business Phone</label>
            <input class="input" name="phone" />
          </div>
          <div class="form-field">
            <label>Opening Cash (₹)</label>
            <input class="input" name="openingCash" type="number" step="0.01" value="0" />
          </div>
          <div class="form-field">
            <label>Primary Bank Name</label>
            <input class="input" name="openingBankName" value="Primary Bank" />
          </div>
          <div class="form-field">
            <label>Opening Bank Balance (₹)</label>
            <input class="input" name="openingBankBalance" type="number" step="0.01" value="0" />
          </div>
          <div class="form-field col-span-2">
            <label>Business Address</label>
            <textarea class="input" name="address" rows="2"></textarea>
          </div>
          <div class="col-span-2" style="display:flex;justify-content:flex-end;gap:10px;margin-top:6px;">
            ${isSecondary ? `<button type="button" class="btn btn-outline" id="btn-cancel-biz-setup">Cancel</button>` : ''}
            <button type="submit" class="btn btn-primary">Save &amp; Open Dashboard</button>
          </div>
        </form>
      </div>
    </div>
  `;
}

function renderDashboard(biz, tr) {
  const s = computeDashboardSummary({
    cashBalance: biz.cashBalance || 0,
    totalBankBalance: biz.totalBankBalance || 0,
    invoices: state.invoices,
    parties: state.parties,
    products: state.products,
    expenses: state.expenses
  });

  const recentTx = state.transactions.slice(0, 8);
  return `
    <div class="kpi-grid">
      <div class="kpi-card" data-nav="invoices"><div class="kpi-label">${escapeHtml(tr.totalSale)}</div><div class="kpi-value green">${formatInr(s.totalSale)}</div></div>
      <div class="kpi-card" data-nav="invoices"><div class="kpi-label">${escapeHtml(tr.thisWeekSale)}</div><div class="kpi-value blue">${formatInr(s.thisWeekSale)}</div></div>
      <div class="kpi-card" data-nav="invoices"><div class="kpi-label">${escapeHtml(tr.totalPurchase)}</div><div class="kpi-value">${formatInr(s.totalPurchase)}</div></div>
      <div class="kpi-card" data-nav="parties"><div class="kpi-label">${escapeHtml(tr.toCollect)}</div><div class="kpi-value green">${formatInr(s.totalDebitor)}</div></div>
      <div class="kpi-card" data-nav="parties"><div class="kpi-label">${escapeHtml(tr.toPay)}</div><div class="kpi-value red">${formatInr(s.totalCreditor)}</div></div>
      <div class="kpi-card" data-nav="stock"><div class="kpi-label">${escapeHtml(tr.stockValue)} (${s.totalProductsCount} items)</div><div class="kpi-value">${formatInr(s.stockValue)}</div></div>
      <div class="kpi-card" data-nav="cashbank"><div class="kpi-label">${escapeHtml(tr.cashBalance)} / Bank</div><div class="kpi-value blue">${formatInr(s.totalBalance)}</div></div>
      <div class="kpi-card" data-nav="reports"><div class="kpi-label">${escapeHtml(tr.netProfit)}</div><div class="kpi-value ${s.netProfit >= 0 ? 'green' : 'red'}">${formatInr(s.netProfit)}</div></div>
    </div>

    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px;margin-bottom:12px;">
        <h3 class="card-title" style="margin:0;">Quick Actions</h3>
        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          <button class="btn btn-primary btn-sm" id="btn-quick-sale">${escapeHtml(tr.newSaleBill)}</button>
          <button class="btn btn-navy btn-sm" id="btn-quick-purchase">${escapeHtml(tr.newPurchaseBill)}</button>
          <button class="btn btn-emerald btn-sm" id="btn-quick-customer">+ ${escapeHtml(tr.addCustomer)}</button>
          <button class="btn btn-outline btn-sm" id="btn-quick-expense">${escapeHtml(tr.addExpense)}</button>
        </div>
      </div>
      ${(s.lowStockCount > 0 || s.outOfStockCount > 0) ? `
        <div style="background:#fffbeb;border:1px solid #fde68a;color:#92400e;padding:10px 12px;border-radius:10px;font-size:12.5px;">
          ⚠️ Stock Alert: <strong>${s.outOfStockCount}</strong> out-of-stock and <strong>${s.lowStockCount}</strong> low-stock items.
        </div>
      ` : ''}
    </div>

    <div class="card">
      <h3 class="card-title">Recent Transactions</h3>
      ${recentTx.length === 0 ? `<p style="color:#64748b;font-size:13px;">No transactions recorded yet.</p>` : `
        <table class="data-table">
          <thead><tr><th>Date</th><th>Type</th><th>Party / Category</th><th>Mode</th><th style="text-align:right;">Amount</th></tr></thead>
          <tbody>
            ${recentTx.map((tx) => `
              <tr>
                <td>${new Date(tx.txDateEpoch || Date.now()).toLocaleDateString('en-IN')}</td>
                <td><span class="badge badge-blue">${escapeHtml(tx.txType)}</span></td>
                <td><strong>${escapeHtml(tx.partyName || tx.category || '-')}</strong><div style="font-size:11px;color:#64748b;">${escapeHtml(tx.note || '')}</div></td>
                <td>${escapeHtml(tx.paymentMode)}</td>
                <td style="text-align:right;font-weight:700;">${formatInr(tx.amount)}</td>
              </tr>
            `).join('')}
          </tbody>
        </table>
      `}
    </div>
  `;
}

function renderParties(tr) {
  const q = state.partySearch.trim().toLowerCase();
  const filtered = state.parties.filter((p) => {
    const qOk = !q || (p.name || '').toLowerCase().includes(q) || (p.mobile || '').includes(q) || (p.businessName || '').toLowerCase().includes(q);
    if (!qOk) return false;
    if (state.partyFilter === 'TO_PAY') return p.partyType === 'SUPPLIER' && (p.currentBalance || 0) > 0;
    if (state.partyFilter === 'TO_COLLECT') return p.partyType === 'CUSTOMER' && (p.currentBalance || 0) > 0;
    if (state.partyFilter === 'CUSTOMERS') return p.partyType === 'CUSTOMER';
    if (state.partyFilter === 'SUPPLIERS') return p.partyType === 'SUPPLIER';
    return true;
  });

  const selected = state.parties.find((p) => p.id === state.selectedPartyId) || filtered[0] || null;
  if (selected && !state.selectedPartyId) state.selectedPartyId = selected.id;

  const partyInv = selected ? state.invoices.filter((i) => i.partyId === selected.id) : [];

  return `
    <div class="toolbar">
      <input class="input" style="max-width:300px;" id="party-search-input" placeholder="Search party name or mobile..." value="${escapeHtml(state.partySearch)}" />
      <div class="pill-row">
        ${[
          ['ALL', 'All'],
          ['TO_COLLECT', 'To Collect'],
          ['TO_PAY', 'To Pay'],
          ['CUSTOMERS', 'Customers'],
          ['SUPPLIERS', 'Suppliers']
        ].map(([k, lbl]) => `<button class="pill ${state.partyFilter === k ? 'active' : ''}" data-party-filter="${k}">${lbl}</button>`).join('')}
      </div>
      <div style="margin-left:auto;display:flex;gap:8px;">
        <button class="btn btn-primary btn-sm" id="btn-add-customer">+ ${escapeHtml(tr.addCustomer)}</button>
        <button class="btn btn-navy btn-sm" id="btn-add-supplier">+ ${escapeHtml(tr.addSupplier)}</button>
      </div>
    </div>

    <div class="split-layout">
      <div class="list-stack">
        ${filtered.length === 0 ? `<div class="card"><p style="color:#64748b;">No parties found.</p></div>` : filtered.map((p) => {
          const isSup = p.partyType === 'SUPPLIER';
          const ch = (p.name || 'P').trim().charAt(0).toUpperCase();
          return `
            <div class="row-card ${selected?.id === p.id ? 'selected' : ''}" data-select-party="${escapeHtml(p.id)}">
              <div style="display:flex;align-items:center;gap:12px;min-width:0;">
                <div class="avatar-sq">${escapeHtml(ch)}</div>
                <div style="min-width:0;">
                  <div style="font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${escapeHtml(p.name)}</div>
                  <div style="font-size:12px;color:#64748b;">${isSup ? 'Supplier' : 'Customer'}${p.mobile ? ` • ${escapeHtml(p.mobile)}` : ''}</div>
                </div>
              </div>
              <div style="text-align:right;">
                <div style="font-weight:700;color:${(p.currentBalance || 0) <= 0 ? '#1e293b' : (isSup ? '#dc2626' : '#059669')};">${formatInr(p.currentBalance || 0)}</div>
                ${(p.currentBalance || 0) > 0 ? `<div style="font-size:10.5px;color:${isSup ? '#dc2626' : '#059669'};">${isSup ? 'To Pay' : 'To Collect'}</div>` : ''}
              </div>
            </div>
          `;
        }).join('')}
      </div>

      <div class="card">
        ${!selected ? `<p style="color:#64748b;">Select a party to view ledger, edit details, or record receipt/payment.</p>` : `
          <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:10px;border-bottom:1px solid #e2e8f0;padding-bottom:12px;margin-bottom:12px;">
            <div>
              <span class="badge ${selected.partyType === 'SUPPLIER' ? 'badge-red' : 'badge-green'}">${selected.partyType}</span>
              <h3 style="margin:6px 0 2px;color:#0f274d;">${escapeHtml(selected.name)}</h3>
              <div style="font-size:12.5px;color:#64748b;">${escapeHtml(selected.mobile || 'No mobile')} ${selected.gstin ? `• GSTIN: ${escapeHtml(selected.gstin)}` : ''}</div>
              ${selected.address ? `<div style="font-size:12px;color:#64748b;margin-top:3px;">${escapeHtml(selected.address)}</div>` : ''}
            </div>
            <div style="display:flex;gap:6px;flex-wrap:wrap;">
              <button class="btn btn-emerald btn-sm" id="btn-settle-party">${selected.partyType === 'CUSTOMER' ? 'Receive Payment' : 'Pay Supplier'}</button>
              <button class="btn btn-outline btn-sm" id="btn-edit-party">Edit</button>
              <button class="btn btn-danger btn-sm" id="btn-delete-party">Delete</button>
            </div>
          </div>
          <div class="kpi-grid" style="grid-template-columns:repeat(3,1fr);margin-bottom:12px;">
            <div class="kpi-card"><div class="kpi-label">Balance</div><div class="kpi-value" style="font-size:17px;">${formatInr(selected.currentBalance || 0)}</div></div>
            <div class="kpi-card"><div class="kpi-label">Total Billed</div><div class="kpi-value" style="font-size:17px;">${formatInr(selected.totalVolume || 0)}</div></div>
            <div class="kpi-card"><div class="kpi-label">Total Settled</div><div class="kpi-value" style="font-size:17px;">${formatInr(selected.totalSettled || 0)}</div></div>
          </div>
          <h4 style="margin:0 0 8px;font-size:13.5px;">Linked Invoices (${partyInv.length})</h4>
          ${partyInv.length === 0 ? `<p style="font-size:12.5px;color:#64748b;">No invoices yet.</p>` : `
            <table class="data-table">
              <thead><tr><th>Invoice #</th><th>Date</th><th>Status</th><th style="text-align:right;">Total</th></tr></thead>
              <tbody>
                ${partyInv.slice(0, 10).map((inv) => `
                  <tr>
                    <td><strong>${escapeHtml(inv.invoiceNumber)}</strong></td>
                    <td>${new Date(inv.invoiceDateEpoch || 0).toLocaleDateString('en-IN')}</td>
                    <td><span class="badge ${inv.status === 'ACTIVE' ? 'badge-green' : 'badge-red'}">${escapeHtml(inv.status)}</span></td>
                    <td style="text-align:right;">${formatInr(inv.grandTotal)}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          `}
        `}
      </div>
    </div>
  `;
}

function renderStock(tr) {
  const q = state.stockSearch.trim().toLowerCase();
  const list = state.products.filter((p) => !q || (p.name || '').toLowerCase().includes(q) || (p.code || '').toLowerCase().includes(q) || (p.category || '').toLowerCase().includes(q));

  return `
    <div class="toolbar">
      <input class="input" style="max-width:320px;" id="stock-search-input" placeholder="Search item name, SKU, or category..." value="${escapeHtml(state.stockSearch)}" />
      <button class="btn btn-primary btn-sm" style="margin-left:auto;" id="btn-add-product">${escapeHtml(tr.addProduct)}</button>
    </div>

    <div class="card">
      ${list.length === 0 ? `<p style="color:#64748b;">No inventory items found. Click "+ Add Item" to create one.</p>` : `
        <table class="data-table">
          <thead>
            <tr>
              <th>Item &amp; SKU</th>
              <th>Category</th>
              <th>Stock</th>
              <th>Avg Cost</th>
              <th>Sale Price</th>
              <th>GST %</th>
              <th>Stock Value</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            ${list.map((p) => {
              const low = (p.currentStock || 0) <= 0
                ? '<span class="badge badge-red">Out of Stock</span>'
                : ((p.currentStock || 0) <= (p.lowStockThreshold || 0) ? '<span class="badge badge-amber">Low</span>' : '<span class="badge badge-green">In Stock</span>');
              return `
                <tr>
                  <td><strong>${escapeHtml(p.name)}</strong><div style="font-size:11px;color:#64748b;">${escapeHtml(p.code)}</div></td>
                  <td>${escapeHtml(p.category)}</td>
                  <td><strong>${p.currentStock} ${escapeHtml(p.unit)}</strong> ${low}</td>
                  <td>${formatInr(p.avgCostPrice)}</td>
                  <td>${formatInr(p.salePrice)}</td>
                  <td>${p.gstPercent}%</td>
                  <td>${formatInr(p.stockValue)}</td>
                  <td>
                    <div style="display:flex;gap:5px;">
                      <button class="btn btn-outline btn-sm" data-adjust-stock="${escapeHtml(p.id)}">+/- Stock</button>
                      <button class="btn btn-outline btn-sm" data-edit-product="${escapeHtml(p.id)}">Edit</button>
                      <button class="btn btn-danger btn-sm" data-delete-product="${escapeHtml(p.id)}">Delete</button>
                    </div>
                  </td>
                </tr>
              `;
            }).join('')}
          </tbody>
        </table>
      `}
    </div>
  `;
}

function renderInvoices(biz, tr) {
  const list = state.invoices.filter((i) => state.invoiceTypeFilter === 'ALL' || i.invoiceType === state.invoiceTypeFilter);
  const selected = state.invoices.find((i) => i.id === state.selectedInvoiceId) || list[0] || null;
  if (selected && !state.selectedInvoiceId) state.selectedInvoiceId = selected.id;
  const party = selected ? state.parties.find((p) => p.id === selected.partyId) : null;

  return `
    <div class="toolbar">
      <div class="pill-row">
        ${[['ALL', 'All Bills'], ['SALE', 'Sales'], ['PURCHASE', 'Purchases']].map(([k, lbl]) => `
          <button class="pill ${state.invoiceTypeFilter === k ? 'active' : ''}" data-inv-filter="${k}">${lbl}</button>
        `).join('')}
      </div>
      <div style="margin-left:auto;display:flex;gap:8px;">
        <button class="btn btn-primary btn-sm" id="btn-new-sale">${escapeHtml(tr.newSaleBill)}</button>
        <button class="btn btn-navy btn-sm" id="btn-new-purchase">${escapeHtml(tr.newPurchaseBill)}</button>
      </div>
    </div>

    <div class="split-layout">
      <div class="list-stack">
        ${list.length === 0 ? `<div class="card"><p style="color:#64748b;">No invoices yet. Create a Sale or Purchase bill.</p></div>` : list.map((inv) => `
          <div class="row-card ${selected?.id === inv.id ? 'selected' : ''}" data-select-invoice="${escapeHtml(inv.id)}">
            <div>
              <div style="font-weight:700;">${escapeHtml(inv.invoiceNumber)} <span class="badge ${inv.invoiceType === 'SALE' ? 'badge-green' : 'badge-blue'}">${escapeHtml(inv.invoiceType)}</span> ${inv.status === 'CANCELLED' ? '<span class="badge badge-red">CANCELLED</span>' : ''}</div>
              <div style="font-size:12px;color:#64748b;">${escapeHtml(inv.partyName)} • ${new Date(inv.invoiceDateEpoch || 0).toLocaleDateString('en-IN')} • ${inv.isGstBill ? 'GST' : 'Without GST'}</div>
            </div>
            <div style="text-align:right;">
              <div style="font-weight:800;">${formatInr(inv.grandTotal)}</div>
              ${(inv.remainingAmount || 0) > 0 ? `<div style="font-size:11px;color:#dc2626;">Due: ${formatInr(inv.remainingAmount)}</div>` : `<div style="font-size:11px;color:#059669;">Paid</div>`}
            </div>
          </div>
        `).join('')}
      </div>

      <div>
        ${!selected ? `<div class="card"><p style="color:#64748b;">Select an invoice to preview &amp; print/export PDF.</p></div>` : `
          <div class="card no-print" style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;">
            <strong>Preview: ${escapeHtml(selected.invoiceNumber)}</strong>
            <div style="display:flex;gap:8px;flex-wrap:wrap;">
              <button class="btn btn-primary btn-sm" id="btn-save-inv-pdf">Save PDF</button>
              <button class="btn btn-outline btn-sm" id="btn-print-inv">Print</button>
              ${selected.status === 'ACTIVE' ? `<button class="btn btn-outline btn-sm" id="btn-edit-inv">Edit</button>` : ''}
              ${selected.status === 'ACTIVE' ? `<button class="btn btn-outline btn-sm" id="btn-cancel-inv" style="color:#d97706;border-color:#fde68a;">Cancel &amp; Reverse</button>` : ''}
              <button class="btn btn-danger btn-sm" id="btn-delete-inv">Delete</button>
            </div>
          </div>
          <div class="print-only-target">
            ${renderThemedInvoiceHtml({ business: biz, invoice: selected, party, bankAccounts: state.bankAccounts })}
          </div>
        `}
      </div>
    </div>
  `;
}

function renderTransactions() {
  return `
    <div class="card">
      <h3 class="card-title">Unified Ledger (${state.transactions.length})</h3>
      ${state.transactions.length === 0 ? `<p style="color:#64748b;">No transactions yet.</p>` : `
        <table class="data-table">
          <thead><tr><th>Date</th><th>Type</th><th>Party / Account</th><th>Category</th><th>Mode</th><th style="text-align:right;">Amount</th></tr></thead>
          <tbody>
            ${state.transactions.map((tx) => `
              <tr>
                <td>${new Date(tx.txDateEpoch || 0).toLocaleDateString('en-IN')}</td>
                <td><span class="badge badge-blue">${escapeHtml(tx.txType)}</span></td>
                <td><strong>${escapeHtml(tx.partyName || '-')}</strong><div style="font-size:11px;color:#64748b;">${escapeHtml(tx.note || '')}</div></td>
                <td>${escapeHtml(tx.category || '-')}</td>
                <td>${escapeHtml(tx.paymentMode)}</td>
                <td style="text-align:right;font-weight:700;">${formatInr(tx.amount)}</td>
              </tr>
            `).join('')}
          </tbody>
        </table>
      `}
    </div>
  `;
}

function renderCashAndBank(biz) {
  return `
    <div class="kpi-grid">
      <div class="kpi-card"><div class="kpi-label">Cash In Hand</div><div class="kpi-value green">${formatInr(biz.cashBalance || 0)}</div></div>
      <div class="kpi-card"><div class="kpi-label">Total Bank Balance</div><div class="kpi-value blue">${formatInr(biz.totalBankBalance || 0)}</div></div>
      <div class="kpi-card"><div class="kpi-label">Combined Liquidity</div><div class="kpi-value">${formatInr((biz.cashBalance || 0) + (biz.totalBankBalance || 0))}</div></div>
    </div>

    <div class="card" style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px;">
      <h3 class="card-title" style="margin:0;">Cash &amp; Bank Operations</h3>
      <div style="display:flex;gap:8px;flex-wrap:wrap;">
        <button class="btn btn-primary btn-sm" id="btn-cash-transfer">Cash In / Out / Bank Transfer</button>
        <button class="btn btn-navy btn-sm" id="btn-add-bank">+ Add Bank Account</button>
      </div>
    </div>

    <div class="card">
      <h3 class="card-title">Bank Accounts (${state.bankAccounts.length})</h3>
      <table class="data-table">
        <thead><tr><th>Bank Name</th><th>Account</th><th>IFSC</th><th style="text-align:right;">Balance</th></tr></thead>
        <tbody>
          ${state.bankAccounts.map((b) => `
            <tr>
              <td><strong>${escapeHtml(b.bankName)}</strong> ${b.isDefault ? '<span class="badge badge-green">Default</span>' : ''}</td>
              <td>${b.accountLast4 ? `•••• ${escapeHtml(b.accountLast4)}` : '-'}</td>
              <td>${escapeHtml(b.ifsc || '-')}</td>
              <td style="text-align:right;font-weight:700;">${formatInr(b.currentBalance || 0)}</td>
            </tr>
          `).join('')}
        </tbody>
      </table>
    </div>
  `;
}

function renderExpenses(tr) {
  const total = round2(state.expenses.reduce((s, e) => s + (e.amount || 0), 0));
  return `
    <div class="toolbar">
      <div class="kpi-card" style="margin:0;padding:10px 16px;">
        <span class="kpi-label">Total Expenses: </span>
        <strong style="color:#dc2626;font-size:16px;">${formatInr(total)}</strong>
      </div>
      <button class="btn btn-primary btn-sm" style="margin-left:auto;" id="btn-add-expense">${escapeHtml(tr.addExpense)}</button>
    </div>

    <div class="card">
      ${state.expenses.length === 0 ? `<p style="color:#64748b;">No expenses recorded yet.</p>` : `
        <table class="data-table">
          <thead><tr><th>Date</th><th>Category</th><th>Payment Mode</th><th>Note</th><th style="text-align:right;">Amount</th></tr></thead>
          <tbody>
            ${state.expenses.map((e) => `
              <tr>
                <td>${new Date(e.expenseDateEpoch || 0).toLocaleDateString('en-IN')}</td>
                <td><strong>${escapeHtml(e.category)}</strong></td>
                <td>${escapeHtml(e.paymentMode)}</td>
                <td>${escapeHtml(e.note || '-')}</td>
                <td style="text-align:right;font-weight:700;color:#dc2626;">${formatInr(e.amount)}</td>
              </tr>
            `).join('')}
          </tbody>
        </table>
      `}
    </div>
  `;
}

function renderProfitLoss() {
  const pl = computeProfitLossReport({
    invoices: state.invoices,
    products: state.products,
    expenses: state.expenses
  });
  return `
    <div class="kpi-grid">
      <div class="kpi-card"><div class="kpi-label">Total Sales (Excl. Tax)</div><div class="kpi-value green">${formatInr(pl.totalSales)}</div></div>
      <div class="kpi-card"><div class="kpi-label">Cost of Goods Sold (COGS)</div><div class="kpi-value">${formatInr(pl.costOfGoodsSold)}</div></div>
      <div class="kpi-card"><div class="kpi-label">Gross Profit</div><div class="kpi-value blue">${formatInr(pl.grossProfit)}</div></div>
      <div class="kpi-card"><div class="kpi-label">Total Operating Expenses</div><div class="kpi-value red">${formatInr(pl.totalExpenses)}</div></div>
      <div class="kpi-card"><div class="kpi-label">Net Profit</div><div class="kpi-value ${pl.netProfit >= 0 ? 'green' : 'red'}">${formatInr(pl.netProfit)}</div></div>
      <div class="kpi-card"><div class="kpi-label">Closing Stock Value</div><div class="kpi-value">${formatInr(pl.closingStockValue)}</div></div>
    </div>
    <div class="card">
      <h3 class="card-title">Period Profit Summary</h3>
      <table class="data-table">
        <thead><tr><th>Period</th><th style="text-align:right;">Net Profit</th></tr></thead>
        <tbody>
          <tr><td>Today</td><td style="text-align:right;font-weight:700;">${formatInr(pl.dailyProfit)}</td></tr>
          <tr><td>This Month</td><td style="text-align:right;font-weight:700;">${formatInr(pl.monthlyProfit)}</td></tr>
          <tr><td>This Year</td><td style="text-align:right;font-weight:700;">${formatInr(pl.yearlyProfit)}</td></tr>
        </tbody>
      </table>
    </div>
  `;
}

function renderBusinessProfile(biz) {
  const logoSrc = biz.logoBase64
    ? (biz.logoBase64.startsWith('data:') ? biz.logoBase64 : `data:image/png;base64,${biz.logoBase64}`)
    : '';
  return `
    <div class="card" style="max-width:860px;">
      <h3 class="card-title">Business Profile (Synced Across Devices)</h3>
      <form id="profile-form" class="form-grid">
        <div class="form-field col-span-2" style="display:flex;align-items:center;gap:16px;">
          <div style="width:96px;height:68px;border:1px dashed #cbd5e1;border-radius:10px;display:grid;place-items:center;overflow:hidden;background:#f8fafc;">
            ${logoSrc ? `<img src="${logoSrc}" style="max-width:100%;max-height:100%;object-fit:contain;" />` : '<span style="font-size:11px;color:#64748b;">No Logo</span>'}
          </div>
          <div>
            <label>Upload Business Logo</label>
            <input type="file" id="logo-file-input" accept="image/*" />
          </div>
        </div>
        <div class="form-field"><label>Business Name *</label><input class="input" name="name" required value="${escapeHtml(biz.name || '')}" /></div>
        <div class="form-field"><label>Business Type</label><input class="input" name="businessType" value="${escapeHtml(biz.businessType || '')}" /></div>
        <div class="form-field"><label>Phone</label><input class="input" name="phone" value="${escapeHtml(biz.phone || '')}" /></div>
        <div class="form-field"><label>Email</label><input class="input" name="email" value="${escapeHtml(biz.email || '')}" /></div>
        <div class="form-field"><label>GSTIN</label><input class="input" name="gstin" value="${escapeHtml(biz.gstin || '')}" /></div>
        <div class="form-field"><label>PAN Number</label><input class="input" name="panNumber" value="${escapeHtml(biz.panNumber || '')}" /></div>
        <div class="form-field"><label>MSME / Udyam Number</label><input class="input" name="msmeNumber" value="${escapeHtml(biz.msmeNumber || '')}" /></div>
        <div class="form-field"><label>Website</label><input class="input" name="website" value="${escapeHtml(biz.website || '')}" /></div>
        <div class="form-field col-span-2"><label>Address</label><textarea class="input" name="address" rows="2">${escapeHtml(biz.address || '')}</textarea></div>
        <div class="col-span-2" style="display:flex;justify-content:flex-end;">
          <button type="submit" class="btn btn-primary">Save Business Profile</button>
        </div>
      </form>
    </div>
  `;
}

function renderInvoiceSettings(biz) {
  const sigSrc = biz.signatureBase64
    ? (biz.signatureBase64.startsWith('data:') ? biz.signatureBase64 : `data:image/png;base64,${biz.signatureBase64}`)
    : '';
  return `
    <div class="card" style="max-width:860px;">
      <h3 class="card-title">Invoice Theme &amp; Billing Settings</h3>
      <form id="inv-settings-form" class="form-grid">
        <div class="form-field"><label>Sale Prefix</label><input class="input" name="saleInvoicePrefix" value="${escapeHtml(biz.saleInvoicePrefix || 'INV-')}" /></div>
        <div class="form-field"><label>Next Sale Counter</label><input class="input" type="number" min="1" name="saleInvoiceCounter" value="${biz.saleInvoiceCounter || 1}" /></div>
        <div class="form-field"><label>Purchase Prefix</label><input class="input" name="purchaseInvoicePrefix" value="${escapeHtml(biz.purchaseInvoicePrefix || 'PUR-')}" /></div>
        <div class="form-field"><label>Next Purchase Counter</label><input class="input" type="number" min="1" name="purchaseInvoiceCounter" value="${biz.purchaseInvoiceCounter || 1}" /></div>
        <div class="form-field"><label>Theme Accent Color</label><input class="input" type="color" name="invoiceThemeColor" value="${escapeHtml(biz.invoiceThemeColor || '#C9A227')}" /></div>
        <div class="form-field"><label>UPI ID for Payment QR</label><input class="input" name="paymentUpiId" value="${escapeHtml(biz.paymentUpiId || '')}" placeholder="merchant@upi" /></div>
        <div class="form-field"><label>Invoice Phone Override</label><input class="input" name="invoicePhone" value="${escapeHtml(biz.invoicePhone || biz.phone || '')}" /></div>
        <div class="form-field"><label>Signature Text</label><input class="input" name="signatureText" value="${escapeHtml(biz.signatureText || '')}" /></div>
        <div class="form-field col-span-2" style="display:flex;align-items:center;gap:14px;">
          <div style="width:120px;height:52px;border:1px dashed #cbd5e1;border-radius:8px;display:grid;place-items:center;background:#f8fafc;">
            ${sigSrc ? `<img src="${sigSrc}" style="max-width:100%;max-height:100%;object-fit:contain;" />` : '<span style="font-size:11px;color:#64748b;">No Signature</span>'}
          </div>
          <div>
            <label>Upload Signature Image</label>
            <input type="file" id="sig-file-input" accept="image/*" />
          </div>
        </div>
        <div class="form-field col-span-2">
          <label>Default Terms &amp; Conditions</label>
          <textarea class="input" name="defaultInvoiceTerms" rows="3">${escapeHtml(biz.defaultInvoiceTerms || '')}</textarea>
        </div>
        <div class="form-field col-span-2" style="display:flex;gap:18px;flex-wrap:wrap;">
          <label style="display:flex;align-items:center;gap:6px;"><input type="checkbox" name="defaultGstBill" ${biz.defaultGstBill !== false ? 'checked' : ''} /> Default GST Bill</label>
          <label style="display:flex;align-items:center;gap:6px;"><input type="checkbox" name="showBankOnInvoice" ${biz.showBankOnInvoice !== false ? 'checked' : ''} /> Show Bank on Invoice</label>
          <label style="display:flex;align-items:center;gap:6px;"><input type="checkbox" name="showSignatureOnInvoice" ${biz.showSignatureOnInvoice !== false ? 'checked' : ''} /> Show Signature</label>
        </div>
        <div class="col-span-2" style="display:flex;justify-content:flex-end;">
          <button type="submit" class="btn btn-primary">Save Invoice Settings</button>
        </div>
      </form>
    </div>
  `;
}

function renderModal(biz) {
  const m = state.modal;
  if (!m) return '';

  let body = '';
  if (m.type === 'party') {
    const p = m.party || {};
    const partyType = m.partyType || p.partyType || 'CUSTOMER';
    body = `
      <h3 style="margin:0 0 14px;">${p.id ? `Edit ${escapeHtml(p.name)}` : (partyType === 'SUPPLIER' ? 'Add Supplier' : 'Add Customer')}</h3>
      <form id="modal-party-form" class="form-grid">
        <input type="hidden" name="id" value="${escapeHtml(p.id || '')}" />
        <input type="hidden" name="partyType" value="${escapeHtml(partyType)}" />
        <div class="form-field"><label>Name *</label><input class="input" name="name" required value="${escapeHtml(p.name || '')}" /></div>
        <div class="form-field"><label>Mobile Number</label><input class="input" name="mobile" value="${escapeHtml(p.mobile || '')}" /></div>
        <div class="form-field"><label>Business Name</label><input class="input" name="businessName" value="${escapeHtml(p.businessName || '')}" /></div>
        <div class="form-field"><label>GSTIN</label><input class="input" name="gstin" value="${escapeHtml(p.gstin || '')}" /></div>
        ${!p.id ? `<div class="form-field"><label>Opening Balance (₹)</label><input class="input" name="openingBalance" type="number" step="0.01" value="0" /></div>` : ''}
        <div class="form-field col-span-2"><label>Address</label><input class="input" name="address" value="${escapeHtml(p.address || '')}" /></div>
        <div class="col-span-2" style="display:flex;justify-content:flex-end;gap:8px;margin-top:8px;">
          <button type="button" class="btn btn-outline" id="btn-close-modal">Cancel</button>
          <button type="submit" class="btn btn-primary">Save</button>
        </div>
      </form>
    `;
  } else if (m.type === 'product') {
    const p = m.product || {};
    body = `
      <h3 style="margin:0 0 14px;">${p.id ? `Edit ${escapeHtml(p.name)}` : 'Add Inventory Item'}</h3>
      <form id="modal-product-form" class="form-grid">
        <input type="hidden" name="id" value="${escapeHtml(p.id || '')}" />
        <div class="form-field"><label>Item Name *</label><input class="input" name="name" required value="${escapeHtml(p.name || '')}" /></div>
        <div class="form-field"><label>SKU / HSN Code</label><input class="input" name="code" value="${escapeHtml(p.code || '')}" /></div>
        <div class="form-field"><label>Category</label><input class="input" name="category" value="${escapeHtml(p.category || 'General')}" /></div>
        <div class="form-field"><label>Unit</label><input class="input" name="unit" value="${escapeHtml(p.unit || 'Pcs')}" /></div>
        <div class="form-field"><label>Purchase Price (₹)</label><input class="input" name="purchasePrice" type="number" step="0.01" value="${p.purchasePrice ?? 0}" /></div>
        <div class="form-field"><label>Sale Price (₹)</label><input class="input" name="salePrice" type="number" step="0.01" value="${p.salePrice ?? 0}" /></div>
        <div class="form-field"><label>GST %</label><input class="input" name="gstPercent" type="number" step="0.01" value="${p.gstPercent ?? 18}" /></div>
        ${!p.id ? `<div class="form-field"><label>Opening Stock</label><input class="input" name="openingStock" type="number" step="0.01" value="0" /></div>` : ''}
        <div class="form-field"><label>Low Stock Alert</label><input class="input" name="lowStockThreshold" type="number" step="0.01" value="${p.lowStockThreshold ?? 5}" /></div>
        <div class="col-span-2" style="display:flex;justify-content:flex-end;gap:8px;margin-top:8px;">
          <button type="button" class="btn btn-outline" id="btn-close-modal">Cancel</button>
          <button type="submit" class="btn btn-primary">Save Item</button>
        </div>
      </form>
    `;
  } else if (m.type === 'adjust_stock') {
    body = `
      <h3 style="margin:0 0 12px;">Adjust Stock: ${escapeHtml(m.product.name)}</h3>
      <p style="font-size:13px;color:#64748b;">Current Stock: <strong>${m.product.currentStock} ${escapeHtml(m.product.unit)}</strong></p>
      <form id="modal-adjust-form" class="form-grid">
        <div class="form-field"><label>Quantity Change (+ add / - remove)</label><input class="input" name="delta" type="number" step="0.01" required /></div>
        <div class="form-field"><label>Note</label><input class="input" name="note" value="Stock adjustment" /></div>
        <div class="col-span-2" style="display:flex;justify-content:flex-end;gap:8px;">
          <button type="button" class="btn btn-outline" id="btn-close-modal">Cancel</button>
          <button type="submit" class="btn btn-primary">Update Stock</button>
        </div>
      </form>
    `;
  } else if (m.type === 'settle') {
    const p = m.party;
    body = `
      <h3 style="margin:0 0 10px;">${p.partyType === 'CUSTOMER' ? `Receive from ${escapeHtml(p.name)}` : `Pay ${escapeHtml(p.name)}`}</h3>
      <p style="font-size:13px;color:#64748b;">Pending Balance: <strong>${formatInr(p.currentBalance || 0)}</strong></p>
      <form id="modal-settle-form" class="form-grid">
        <div class="form-field"><label>Amount (₹) *</label><input class="input" name="amount" type="number" step="0.01" required value="${(p.currentBalance || 0) > 0 ? p.currentBalance : ''}" /></div>
        <div class="form-field"><label>Payment Mode</label>
          <select class="input" name="paymentMode">
            <option value="CASH">CASH</option>
            <option value="BANK">BANK</option>
          </select>
        </div>
        <div class="form-field"><label>Bank Account</label>
          <select class="input" name="bankAccountId">
            ${state.bankAccounts.map((b) => `<option value="${escapeHtml(b.id)}">${escapeHtml(b.bankName)}</option>`).join('')}
          </select>
        </div>
        <div class="form-field"><label>Note</label><input class="input" name="note" /></div>
        <div class="col-span-2" style="display:flex;justify-content:flex-end;gap:8px;">
          <button type="button" class="btn btn-outline" id="btn-close-modal">Cancel</button>
          <button type="submit" class="btn btn-emerald">Save Settlement</button>
        </div>
      </form>
    `;
  } else if (m.type === 'expense') {
    body = `
      <h3 style="margin:0 0 12px;">Add Expense</h3>
      <form id="modal-expense-form" class="form-grid">
        <div class="form-field"><label>Category *</label><input class="input" name="category" value="Rent / Utilities" required /></div>
        <div class="form-field"><label>Amount (₹) *</label><input class="input" name="amount" type="number" step="0.01" required /></div>
        <div class="form-field"><label>Mode</label><select class="input" name="paymentMode"><option value="CASH">CASH</option><option value="BANK">BANK</option></select></div>
        <div class="form-field"><label>Bank Account</label><select class="input" name="bankAccountId">${state.bankAccounts.map((b) => `<option value="${escapeHtml(b.id)}">${escapeHtml(b.bankName)}</option>`).join('')}</select></div>
        <div class="form-field col-span-2"><label>Note</label><input class="input" name="note" /></div>
        <div class="col-span-2" style="display:flex;justify-content:flex-end;gap:8px;">
          <button type="button" class="btn btn-outline" id="btn-close-modal">Cancel</button>
          <button type="submit" class="btn btn-primary">Save Expense</button>
        </div>
      </form>
    `;
  } else if (m.type === 'cash_transfer') {
    body = `
      <h3 style="margin:0 0 12px;">Cash &amp; Bank Transfer</h3>
      <form id="modal-transfer-form" class="form-grid">
        <div class="form-field"><label>Operation</label>
          <select class="input" name="txType">
            <option value="CASH_IN">Cash In (+)</option>
            <option value="CASH_OUT">Cash Out (-)</option>
            <option value="BANK_DEPOSIT">Deposit Cash to Bank</option>
            <option value="BANK_WITHDRAWAL">Withdraw Bank to Cash</option>
          </select>
        </div>
        <div class="form-field"><label>Amount (₹) *</label><input class="input" name="amount" type="number" step="0.01" required /></div>
        <div class="form-field"><label>Bank Account</label><select class="input" name="bankAccountId">${state.bankAccounts.map((b) => `<option value="${escapeHtml(b.id)}">${escapeHtml(b.bankName)}</option>`).join('')}</select></div>
        <div class="form-field"><label>Note</label><input class="input" name="note" /></div>
        <div class="col-span-2" style="display:flex;justify-content:flex-end;gap:8px;">
          <button type="button" class="btn btn-outline" id="btn-close-modal">Cancel</button>
          <button type="submit" class="btn btn-primary">Submit</button>
        </div>
      </form>
    `;
  } else if (m.type === 'add_bank') {
    body = `
      <h3 style="margin:0 0 12px;">Add Bank Account</h3>
      <form id="modal-bank-form" class="form-grid">
        <div class="form-field"><label>Bank Name *</label><input class="input" name="bankName" required /></div>
        <div class="form-field"><label>Last 4 Digits</label><input class="input" name="accountLast4" maxlength="4" /></div>
        <div class="form-field"><label>IFSC Code</label><input class="input" name="ifsc" /></div>
        <div class="form-field"><label>Opening Balance (₹)</label><input class="input" name="openingBalance" type="number" step="0.01" value="0" /></div>
        <div class="col-span-2" style="display:flex;justify-content:flex-end;gap:8px;">
          <button type="button" class="btn btn-outline" id="btn-close-modal">Cancel</button>
          <button type="submit" class="btn btn-primary">Add Bank</button>
        </div>
      </form>
    `;
  } else if (m.type === 'create_invoice') {
    const isSale = m.invoiceType === 'SALE';
    const isEditing = Boolean(m.editingInvoiceId);
    const eligibleParties = state.parties.filter((p) => p.partyType === (isSale ? 'CUSTOMER' : 'SUPPLIER'));
    const defaultPrefix = isSale ? (biz.saleInvoicePrefix || 'INV-') : (biz.purchaseInvoicePrefix || 'PUR-');
    const defaultNo = `${defaultPrefix}${isSale ? (biz.saleInvoiceCounter || 1) : (biz.purchaseInvoiceCounter || 1)}`;
    const draft = m.draft;

    const computedLines = draft.items.map((it) => {
      const prod = state.products.find((p) => p.id === it.productId);
      if (!prod) return null;
      return computeLineItem({
        productId: prod.id,
        productCode: prod.code,
        productName: prod.name,
        unit: prod.unit,
        quantity: it.quantity,
        rate: it.rate,
        discountAmount: it.discountAmount,
        gstPercent: it.gstPercent,
        isGstBill: draft.isGstBill,
        costAtSale: prod.avgCostPrice || 0
      });
    }).filter(Boolean);
    const grandTotal = round2(computedLines.reduce((s, l) => s + l.lineTotal, 0));

    body = `
      <h3 style="margin:0 0 12px;">${isEditing ? 'Edit' : 'Create'} ${isSale ? 'Sale' : 'Purchase'} Invoice</h3>
      ${eligibleParties.length === 0 || state.products.length === 0 ? `
        <p style="color:#dc2626;font-size:13px;">Please add at least one ${isSale ? 'Customer' : 'Supplier'} and one Inventory Item first.</p>
        <div style="text-align:right;"><button class="btn btn-outline" id="btn-close-modal">Close</button></div>
      ` : `
        <form id="modal-invoice-form" class="form-grid">
          <div class="form-field">
            <label>Invoice Number *</label>
            <input class="input" id="inv-num-input" value="${escapeHtml(draft.invoiceNumber || defaultNo)}" required />
          </div>
          <div class="form-field">
            <label>Invoice Date *</label>
            <input class="input" id="inv-date-input" type="date" value="${escapeHtml(draft.dateStr || toInputDateValue(Date.now()))}" required />
          </div>
          <div class="form-field col-span-2">
            <label>${isSale ? 'Customer' : 'Supplier'} *</label>
            <select class="input" id="inv-party-select">
              ${eligibleParties.map((p) => `<option value="${escapeHtml(p.id)}" ${draft.partyId === p.id ? 'selected' : ''}>${escapeHtml(p.name)}</option>`).join('')}
            </select>
          </div>
          <div class="form-field col-span-2" style="display:flex;gap:18px;align-items:center;">
            <label style="display:flex;align-items:center;gap:6px;margin:0;"><input type="checkbox" id="inv-gst-chk" ${draft.isGstBill ? 'checked' : ''} /> GST Bill (Uncheck for Without GST)</label>
            <label style="display:flex;align-items:center;gap:6px;margin:0;"><input type="checkbox" id="inv-inter-chk" ${draft.isInterState ? 'checked' : ''} /> Inter-State (IGST)</label>
          </div>

          <div class="col-span-2" style="border:1px solid #e2e8f0;border-radius:10px;padding:10px;background:#f8fafc;">
            <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;">
              <strong>Line Items</strong>
              <button type="button" class="btn btn-outline btn-sm" id="btn-add-inv-line">+ Add Line</button>
            </div>
            ${draft.items.map((line, idx) => `
              <div style="display:grid;grid-template-columns:2fr 0.8fr 1fr 0.9fr 0.8fr auto;gap:6px;margin-bottom:6px;align-items:center;">
                <select class="input inv-line-prod" data-idx="${idx}">
                  ${state.products.map((p) => {
                    const avail = round2((p.currentStock || 0) + (isSale && isEditing ? (m.originalQtyByProduct?.[p.id] || 0) : 0));
                    return `<option value="${escapeHtml(p.id)}" ${line.productId === p.id ? 'selected' : ''}>${escapeHtml(p.name)} (Stk: ${avail})</option>`;
                  }).join('')}
                </select>
                <input class="input inv-line-qty" data-idx="${idx}" type="number" step="0.01" value="${line.quantity}" placeholder="Qty" />
                <input class="input inv-line-rate" data-idx="${idx}" type="number" step="0.01" value="${line.rate}" placeholder="Rate" />
                <input class="input inv-line-disc" data-idx="${idx}" type="number" step="0.01" value="${line.discountAmount}" placeholder="Disc" />
                <input class="input inv-line-gst" data-idx="${idx}" type="number" step="0.01" value="${line.gstPercent}" placeholder="GST%" ${!draft.isGstBill ? 'disabled' : ''} />
                <button type="button" class="btn btn-danger btn-sm inv-line-del" data-idx="${idx}">×</button>
              </div>
            `).join('')}
          </div>

          <div class="form-field">
            <label>Payment Mode</label>
            <select class="input" id="inv-pay-mode">
              <option value="CASH" ${draft.paymentMode === 'CASH' ? 'selected' : ''}>CASH</option>
              <option value="BANK" ${draft.paymentMode === 'BANK' ? 'selected' : ''}>BANK</option>
              <option value="CREDIT" ${draft.paymentMode === 'CREDIT' ? 'selected' : ''}>CREDIT (Udhar)</option>
            </select>
          </div>
          <div class="form-field">
            <label>Paid Amount (Grand Total: ${formatInr(grandTotal)})</label>
            <input class="input" id="inv-paid-input" type="number" step="0.01" value="${draft.paidTouched ? (draft.paidAmount ?? 0) : (draft.paymentMode === 'CREDIT' ? 0 : grandTotal)}" />
          </div>
          <div class="form-field">
            <label>Bank Account</label>
            <select class="input" id="inv-bank-select">${state.bankAccounts.map((b) => `<option value="${escapeHtml(b.id)}" ${(draft.bankAccountId ? draft.bankAccountId === b.id : b.isDefault) ? 'selected' : ''}>${escapeHtml(b.bankName)}</option>`).join('')}</select>
          </div>
          <div class="form-field"><label>Notes</label><input class="input" id="inv-notes-input" value="${escapeHtml(draft.notes || '')}" /></div>

          <div class="col-span-2" style="display:flex;justify-content:space-between;align-items:center;margin-top:6px;">
            <div style="font-size:15px;font-weight:800;color:#0f274d;">Grand Total: ${formatInr(grandTotal)}</div>
            <div style="display:flex;gap:8px;">
              <button type="button" class="btn btn-outline" id="btn-close-modal">Cancel</button>
              <button type="submit" class="btn btn-primary">${isEditing ? 'Update &amp; Sync Bill' : 'Save &amp; Sync Bill'}</button>
            </div>
          </div>
        </form>
      `}
    `;
  }

  return `
    <div class="modal-backdrop" id="modal-backdrop">
      <div class="modal-card">${body}</div>
    </div>
  `;
}

function renderApp() {
  if (IS_OAUTH_BRIDGE) {
    return renderOAuthBridgeScreen();
  }
  if (state.authLoading) {
    return `<div class="auth-wrapper"><div class="auth-card" style="text-align:center;"><h3>Loading MD Business Manager...</h3></div></div>`;
  }
  if (!state.user) return renderAuthScreen();
  if (state.route === 'add_business' || state.businesses.length === 0) {
    return renderBusinessSetupScreen(state.businesses.length > 0);
  }

  const biz = getActiveBusiness();
  const tr = t(state.lang);

  const navItems = [
    ['dashboard', '📊', tr.navDashboard],
    ['parties', '👥', tr.navParties],
    ['stock', '📦', tr.navStock],
    ['invoices', '🧾', tr.navInvoices],
    ['transactions', '🔁', tr.navTransactions],
    ['cashbank', '🏦', tr.navCashBank],
    ['expenses', '💸', tr.navExpenses],
    ['reports', '📈', tr.navReports],
    ['profile', '🏢', tr.navProfile],
    ['inv_settings', '⚙️', tr.navInvoiceSettings]
  ];

  const currentNav = navItems.find((n) => n[0] === state.route) || navItems[0];
  let content = '';
  if (state.route === 'dashboard') content = renderDashboard(biz, tr);
  else if (state.route === 'parties') content = renderParties(tr);
  else if (state.route === 'stock') content = renderStock(tr);
  else if (state.route === 'invoices') content = renderInvoices(biz, tr);
  else if (state.route === 'transactions') content = renderTransactions();
  else if (state.route === 'cashbank') content = renderCashAndBank(biz);
  else if (state.route === 'expenses') content = renderExpenses(tr);
  else if (state.route === 'reports') content = renderProfitLoss();
  else if (state.route === 'profile') content = renderBusinessProfile(biz);
  else if (state.route === 'inv_settings') content = renderInvoiceSettings(biz);

  return `
    <div class="app-shell">
      <aside class="sidebar ${state.sidebarOpen ? 'open' : ''}">
        <div class="brand-box">
          <div class="brand-badge">MD</div>
          <div>
            <div class="brand-title">${escapeHtml(tr.appTitle)}</div>
            <div class="sync-pill"><span class="sync-dot"></span> ${state.user?.uid === LOCAL_PC_UID ? 'Offline PC Vault' : escapeHtml(tr.syncedLive)}</div>
          </div>
        </div>

        <div class="biz-switcher">
          <select id="biz-select">
            ${state.businesses.map((b) => `<option value="${escapeHtml(b.id)}" ${b.id === biz.id ? 'selected' : ''}>${escapeHtml(b.name)}</option>`).join('')}
          </select>
          <button class="btn-icon-ghost" id="btn-add-biz" title="Add New Business">+</button>
        </div>

        <nav class="nav-list">
          ${navItems.map(([key, icon, lbl]) => `
            <button class="nav-item ${state.route === key ? 'active' : ''}" data-nav="${key}">
              <span>${icon}</span><span>${escapeHtml(lbl)}</span>
            </button>
          `).join('')}
        </nav>

        <div class="sidebar-footer">
          <div class="user-chip" title="${escapeHtml(state.user.email || '')}">👤 ${escapeHtml(state.user.displayName || state.user.email || 'Owner')}</div>
          <div class="sidebar-actions">
            <button id="btn-toggle-lang">${state.lang === 'hi' ? 'EN' : 'हिंदी'}</button>
            <button id="btn-export-backup">Backup</button>
            ${state.user?.uid === LOCAL_PC_UID ? `<button id="btn-import-backup">Restore</button>` : ''}
            <button id="btn-sign-out">${state.user?.uid === LOCAL_PC_UID ? 'Switch Mode' : escapeHtml(tr.signOut)}</button>
          </div>
          <input type="file" id="input-import-backup" accept=".json,application/json" style="display:none;" />
        </div>
      </aside>

      <main class="main-area">
        <header class="topbar">
          <div class="topbar-left">
            <button class="mobile-menu-btn" id="btn-mobile-menu">☰</button>
            <h1 class="page-title">${escapeHtml(currentNav[2])}</h1>
          </div>
          <div class="topbar-actions">
            <button class="btn btn-primary btn-sm" id="btn-top-sale">${escapeHtml(tr.newSaleBill)}</button>
            <button class="btn btn-outline btn-sm" id="btn-top-purchase">${escapeHtml(tr.newPurchaseBill)}</button>
          </div>
        </header>
        <div class="content-scroll">${content}</div>
      </main>
    </div>
    ${renderModal(biz)}
    ${state.toast ? `<div class="toast">${escapeHtml(state.toast)}</div>` : ''}
  `;
}

function openCreateInvoiceModal(invoiceType) {
  const biz = getActiveBusiness();
  const isSale = invoiceType === 'SALE';
  const eligible = state.parties.filter((p) => p.partyType === (isSale ? 'CUSTOMER' : 'SUPPLIER'));
  const firstProd = state.products[0];
  const prefix = isSale ? (biz.saleInvoicePrefix || 'INV-') : (biz.purchaseInvoicePrefix || 'PUR-');
  const num = `${prefix}${isSale ? (biz.saleInvoiceCounter || 1) : (biz.purchaseInvoiceCounter || 1)}`;

  state.modal = {
    type: 'create_invoice',
    invoiceType,
    editingInvoiceId: null,
    originalQtyByProduct: {},
    draft: {
      invoiceNumber: num,
      dateStr: toInputDateValue(Date.now()),
      partyId: eligible[0]?.id || '',
      isGstBill: biz.defaultGstBill !== false,
      isInterState: Boolean(biz.defaultInterState),
      paymentMode: 'CASH',
      paidAmount: firstProd ? (isSale ? firstProd.salePrice : firstProd.purchasePrice) : 0,
      paidTouched: false,
      bankAccountId: state.bankAccounts.find((b) => b.isDefault)?.id || state.bankAccounts[0]?.id || '',
      notes: '',
      items: firstProd ? [{
        productId: firstProd.id,
        quantity: 1,
        rate: isSale ? (firstProd.salePrice || 0) : (firstProd.purchasePrice || 0),
        discountAmount: 0,
        gstPercent: firstProd.gstPercent || 0
      }] : []
    }
  };
  render();
}

function openEditInvoiceModal(inv) {
  const originalQtyByProduct = {};
  (inv.items || []).forEach((it) => {
    originalQtyByProduct[it.productId] = round2((originalQtyByProduct[it.productId] || 0) + (Number(it.quantity) || 0));
  });
  state.modal = {
    type: 'create_invoice',
    invoiceType: inv.invoiceType,
    editingInvoiceId: inv.id,
    originalQtyByProduct,
    draft: {
      invoiceNumber: inv.invoiceNumber || '',
      dateStr: toInputDateValue(inv.invoiceDateEpoch || Date.now()),
      partyId: inv.partyId || '',
      isGstBill: Boolean(inv.isGstBill),
      isInterState: Boolean(inv.isInterState),
      paymentMode: inv.paymentMode || 'CASH',
      paidAmount: Number(inv.paidAmount) || 0,
      paidTouched: true,
      bankAccountId: inv.bankAccountId || state.bankAccounts.find((b) => b.isDefault)?.id || state.bankAccounts[0]?.id || '',
      notes: inv.notes || '',
      items: (inv.items || []).map((it) => ({
        productId: it.productId,
        quantity: Number(it.quantity) || 0,
        rate: Number(it.rate) || 0,
        discountAmount: Number(it.discountAmount) || 0,
        gstPercent: Number(it.gstPercent) || 0
      }))
    }
  };
  render();
}

function bindEvents() {
  document.getElementById('btn-bridge-google')?.addEventListener('click', async () => {
    state.bridgeStatus = 'busy';
    state.bridgeMessage = '';
    render();
    try {
      const res = await signInWithGoogleDesktop();
      await sendBridgeTokensToDesktop(res);
    } catch (e) {
      if (e?.code === 'auth/popup-blocked') {
        await signInWithGoogleRedirectDesktop();
        return;
      }
      state.bridgeStatus = 'error';
      state.bridgeMessage = formatAuthError(e);
      render();
    }
  });
  const activateOfflinePc = () => {
    setStoredMode('local');
    state.localModeSelected = true;
    state.authLoading = false;
    state.authError = '';
    state.authBusy = false;
    state.oauthWaitingBrowser = false;
    state.user = buildLocalPcUser();
    initUserSession(state.user);
    render();
  };
  document.getElementById('btn-offline-pc')?.addEventListener('click', activateOfflinePc);
  document.getElementById('btn-error-offline-pc')?.addEventListener('click', activateOfflinePc);
  document.getElementById('btn-auth-lang')?.addEventListener('click', () => {
    state.lang = state.lang === 'hi' ? 'en' : 'hi';
    render();
  });
  document.getElementById('tab-auth-google')?.addEventListener('click', () => {
    state.authTab = 'google'; state.authError = ''; render();
  });
  document.getElementById('tab-auth-email')?.addEventListener('click', () => {
    state.authTab = 'email'; state.authError = ''; render();
  });
  document.getElementById('btn-cancel-google')?.addEventListener('click', () => {
    state.authBusy = false;
    state.oauthWaitingBrowser = false;
    state.authError = '';
    render();
  });
  document.getElementById('btn-google-signin')?.addEventListener('click', async () => {
    state.authBusy = true;
    state.authError = '';
    if (window.mdDesktop?.startGoogleSignIn) {
      state.oauthWaitingBrowser = true;
      render();
      try {
        await window.mdDesktop.startGoogleSignIn();
      } catch (e) {
        state.authError = formatAuthError(e);
        state.authBusy = false;
        state.oauthWaitingBrowser = false;
        render();
      }
      return;
    }
    render();
    try {
      await signInWithGoogleDesktop();
    } catch (e) {
      state.authError = formatAuthError(e);
      state.authBusy = false;
      render();
    }
  });
  document.getElementById('link-toggle-authmode')?.addEventListener('click', (e) => {
    e.preventDefault();
    state.authMode = state.authMode === 'signin' ? 'signup' : 'signin';
    state.authError = '';
    render();
  });
  document.getElementById('link-forgot-pwd')?.addEventListener('click', async (e) => {
    e.preventDefault();
    const email = document.getElementById('auth-email')?.value || '';
    if (!email) { state.authError = 'Enter your email address first.'; render(); return; }
    try {
      await resetPasswordDesktop(email);
      showToast('Password reset email sent!');
    } catch (err) {
      state.authError = formatAuthError(err);
      render();
    }
  });
  document.getElementById('email-auth-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const email = document.getElementById('auth-email').value;
    const pwd = document.getElementById('auth-password').value;
    const name = document.getElementById('auth-name')?.value || '';
    state.authBusy = true; state.authError = ''; render();
    try {
      if (state.authMode === 'signup') await signUpWithEmailDesktop(name, email, pwd);
      else await signInWithEmailDesktop(email, pwd);
    } catch (err) {
      state.authError = formatAuthError(err);
      state.authBusy = false;
      render();
    }
  });

  document.getElementById('biz-setup-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    try {
      const id = await createBusiness(state.user.uid, Object.fromEntries(fd.entries()));
      state.activeBizId = id;
      state.route = 'dashboard';
      subscribeBusinessCollections(state.user.uid, id);
      showToast('Business created & synced!');
    } catch (err) { showToast(err?.message || 'Failed creating business'); }
  });
  document.getElementById('btn-cancel-biz-setup')?.addEventListener('click', () => {
    state.route = 'dashboard'; render();
  });

  document.querySelectorAll('[data-nav]').forEach((el) => {
    el.addEventListener('click', () => {
      state.route = el.dataset.nav;
      state.sidebarOpen = false;
      render();
    });
  });

  document.getElementById('btn-mobile-menu')?.addEventListener('click', () => {
    state.sidebarOpen = !state.sidebarOpen;
    render();
  });
  document.getElementById('biz-select')?.addEventListener('change', async (e) => {
    const id = e.target.value;
    state.activeBizId = id;
    subscribeBusinessCollections(state.user.uid, id);
    await switchActiveBusiness(state.user.uid, id);
  });
  document.getElementById('btn-add-biz')?.addEventListener('click', () => {
    state.route = 'add_business'; render();
  });
  document.getElementById('btn-toggle-lang')?.addEventListener('click', async () => {
    const next = state.lang === 'hi' ? 'en' : 'hi';
    state.lang = next;
    render();
    await updateLanguagePreference(state.user.uid, next);
  });
  document.getElementById('btn-sign-out')?.addEventListener('click', async () => {
    if (state.user?.uid === LOCAL_PC_UID) {
      setStoredMode('');
      state.localModeSelected = false;
      state.user = null;
      initUserSession(null);
      render();
      return;
    }
    setStoredMode('');
    await signOutDesktop();
  });
  document.getElementById('btn-export-backup')?.addEventListener('click', async () => {
    const biz = getActiveBusiness();
    const json = buildBackupJson({
      business: biz,
      bankAccounts: state.bankAccounts,
      parties: state.parties,
      products: state.products,
      invoices: state.invoices,
      expenses: state.expenses
    });
    if (window.mdDesktop?.saveJsonBackup) {
      const res = await window.mdDesktop.saveJsonBackup('md_business_backup.json', json);
      if (!res.canceled) showToast(`Backup saved to ${res.filePath}`);
    } else {
      const blob = new Blob([json], { type: 'application/json' });
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = 'md_business_backup.json';
      a.click();
    }
  });
  document.getElementById('btn-import-backup')?.addEventListener('click', () => {
    document.getElementById('input-import-backup')?.click();
  });
  document.getElementById('input-import-backup')?.addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const text = await file.text();
      const bizId = await restoreBusinessFromBackupJson(state.user.uid, text);
      state.activeBizId = bizId;
      state.route = 'dashboard';
      subscribeBusinessCollections(state.user.uid, bizId);
      showToast('Backup restored into Offline PC Vault!');
    } catch (err) {
      showToast(err?.message || 'Backup restore failed.');
    }
    e.target.value = '';
  });

  document.getElementById('btn-top-sale')?.addEventListener('click', () => openCreateInvoiceModal('SALE'));
  document.getElementById('btn-top-purchase')?.addEventListener('click', () => openCreateInvoiceModal('PURCHASE'));
  document.getElementById('btn-quick-sale')?.addEventListener('click', () => openCreateInvoiceModal('SALE'));
  document.getElementById('btn-quick-purchase')?.addEventListener('click', () => openCreateInvoiceModal('PURCHASE'));
  document.getElementById('btn-new-sale')?.addEventListener('click', () => openCreateInvoiceModal('SALE'));
  document.getElementById('btn-new-purchase')?.addEventListener('click', () => openCreateInvoiceModal('PURCHASE'));
  document.getElementById('btn-quick-customer')?.addEventListener('click', () => { state.modal = { type: 'party', partyType: 'CUSTOMER' }; render(); });
  document.getElementById('btn-quick-expense')?.addEventListener('click', () => { state.modal = { type: 'expense' }; render(); });

  // Parties
  document.getElementById('party-search-input')?.addEventListener('input', (e) => { state.partySearch = e.target.value; render(); });
  document.querySelectorAll('[data-party-filter]').forEach((el) => {
    el.addEventListener('click', () => { state.partyFilter = el.dataset.partyFilter; render(); });
  });
  document.querySelectorAll('[data-select-party]').forEach((el) => {
    el.addEventListener('click', () => { state.selectedPartyId = el.dataset.selectParty; render(); });
  });
  document.getElementById('btn-add-customer')?.addEventListener('click', () => { state.modal = { type: 'party', partyType: 'CUSTOMER' }; render(); });
  document.getElementById('btn-add-supplier')?.addEventListener('click', () => { state.modal = { type: 'party', partyType: 'SUPPLIER' }; render(); });
  document.getElementById('btn-edit-party')?.addEventListener('click', () => {
    const p = state.parties.find((x) => x.id === state.selectedPartyId);
    if (p) { state.modal = { type: 'party', party: p }; render(); }
  });
  document.getElementById('btn-settle-party')?.addEventListener('click', () => {
    const p = state.parties.find((x) => x.id === state.selectedPartyId);
    if (p) { state.modal = { type: 'settle', party: p }; render(); }
  });
  document.getElementById('btn-delete-party')?.addEventListener('click', async () => {
    const p = state.parties.find((x) => x.id === state.selectedPartyId);
    if (!p) return;
    try {
      await deletePartyWithSafeguard(state.user.uid, state.activeBizId, p);
      state.selectedPartyId = '';
      showToast('Party deleted');
    } catch (err) { showToast(err?.message || 'Cannot delete party'); }
  });

  // Stock
  document.getElementById('stock-search-input')?.addEventListener('input', (e) => { state.stockSearch = e.target.value; render(); });
  document.getElementById('btn-add-product')?.addEventListener('click', () => { state.modal = { type: 'product' }; render(); });
  document.querySelectorAll('[data-edit-product]').forEach((el) => {
    el.addEventListener('click', () => {
      const p = state.products.find((x) => x.id === el.dataset.editProduct);
      if (p) { state.modal = { type: 'product', product: p }; render(); }
    });
  });
  document.querySelectorAll('[data-adjust-stock]').forEach((el) => {
    el.addEventListener('click', () => {
      const p = state.products.find((x) => x.id === el.dataset.adjustStock);
      if (p) { state.modal = { type: 'adjust_stock', product: p }; render(); }
    });
  });
  document.querySelectorAll('[data-delete-product]').forEach((el) => {
    el.addEventListener('click', async () => {
      const p = state.products.find((x) => x.id === el.dataset.deleteProduct);
      if (!p) return;
      if (!window.confirm(`Delete "${p.name}"? Its stock movement history will also be removed.`)) return;
      try {
        await deleteProduct(state.user.uid, state.activeBizId, p.id);
        showToast('Product deleted');
      } catch (err) { showToast(err?.message || 'Delete failed'); }
    });
  });

  // Invoices
  document.querySelectorAll('[data-inv-filter]').forEach((el) => {
    el.addEventListener('click', () => { state.invoiceTypeFilter = el.dataset.invFilter; render(); });
  });
  document.querySelectorAll('[data-select-invoice]').forEach((el) => {
    el.addEventListener('click', () => { state.selectedInvoiceId = el.dataset.selectInvoice; render(); });
  });
  document.getElementById('btn-save-inv-pdf')?.addEventListener('click', async () => {
    const inv = state.invoices.find((i) => i.id === state.selectedInvoiceId);
    if (window.mdDesktop?.savePdf) {
      const res = await window.mdDesktop.savePdf(`${inv?.invoiceNumber || 'Invoice'}.pdf`);
      if (!res.canceled) showToast(`Saved PDF to ${res.filePath}`);
    } else {
      window.print();
    }
  });
  document.getElementById('btn-print-inv')?.addEventListener('click', async () => {
    if (window.mdDesktop?.printPage) await window.mdDesktop.printPage();
    else window.print();
  });
  document.getElementById('btn-edit-inv')?.addEventListener('click', () => {
    const inv = state.invoices.find((i) => i.id === state.selectedInvoiceId);
    if (inv && inv.status === 'ACTIVE') openEditInvoiceModal(inv);
  });
  document.getElementById('btn-cancel-inv')?.addEventListener('click', async () => {
    const inv = state.invoices.find((i) => i.id === state.selectedInvoiceId);
    if (!inv) return;
    try {
      await cancelInvoiceAtomic(state.user.uid, state.activeBizId, inv.id, 'Cancelled from Windows Desktop');
      showToast('Invoice cancelled & reversed');
    } catch (err) { showToast(err?.message || 'Cancel failed'); }
  });
  document.getElementById('btn-delete-inv')?.addEventListener('click', async () => {
    const inv = state.invoices.find((i) => i.id === state.selectedInvoiceId);
    if (!inv) return;
    const msg = inv.status === 'ACTIVE'
      ? `Delete active invoice ${inv.invoiceNumber}? This will reverse stock, party balance, and cash/bank, and permanently delete the bill.`
      : `Permanently delete cancelled invoice ${inv.invoiceNumber}?`;
    if (!window.confirm(msg)) return;
    try {
      await deleteInvoiceAtomic(state.user.uid, state.activeBizId, inv.id);
      state.selectedInvoiceId = '';
      showToast('Invoice deleted');
    } catch (err) { showToast(err?.message || 'Delete failed'); }
  });

  // Cash/Bank & Expenses
  document.getElementById('btn-cash-transfer')?.addEventListener('click', () => { state.modal = { type: 'cash_transfer' }; render(); });
  document.getElementById('btn-add-bank')?.addEventListener('click', () => { state.modal = { type: 'add_bank' }; render(); });
  document.getElementById('btn-add-expense')?.addEventListener('click', () => { state.modal = { type: 'expense' }; render(); });

  // Profile & Invoice settings
  document.getElementById('logo-file-input')?.addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const biz = getActiveBusiness();
    const b64 = await compressImageToBase64(file, 420);
    await updateBusinessProfile(state.user.uid, { ...biz, logoBase64: b64 });
    showToast('Logo uploaded & synced!');
  });
  document.getElementById('profile-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const biz = getActiveBusiness();
    const data = Object.fromEntries(new FormData(e.target).entries());
    await updateBusinessProfile(state.user.uid, { ...biz, ...data });
    showToast('Business profile saved!');
  });

  document.getElementById('sig-file-input')?.addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const biz = getActiveBusiness();
    const b64 = await compressImageToBase64(file, 360);
    await updateInvoiceSettings(state.user.uid, { ...biz, signatureBase64: b64 });
    showToast('Signature uploaded & synced!');
  });
  document.getElementById('inv-settings-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const biz = getActiveBusiness();
    const fd = new FormData(e.target);
    const updated = {
      ...biz,
      ...Object.fromEntries(fd.entries()),
      defaultGstBill: fd.get('defaultGstBill') === 'on',
      showBankOnInvoice: fd.get('showBankOnInvoice') === 'on',
      showSignatureOnInvoice: fd.get('showSignatureOnInvoice') === 'on'
    };
    await updateInvoiceSettings(state.user.uid, updated);
    showToast('Invoice settings saved!');
  });

  // Modal bindings
  document.getElementById('btn-close-modal')?.addEventListener('click', () => { state.modal = null; render(); });
  document.getElementById('modal-backdrop')?.addEventListener('click', (e) => {
    if (e.target.id === 'modal-backdrop') { state.modal = null; render(); }
  });

  document.getElementById('modal-party-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(e.target).entries());
    try {
      await saveParty(state.user.uid, state.activeBizId, data);
      state.modal = null;
      showToast('Party saved & synced!');
    } catch (err) { showToast(err?.message || 'Save failed'); }
  });

  document.getElementById('modal-product-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(e.target).entries());
    try {
      await saveProduct(state.user.uid, state.activeBizId, data);
      state.modal = null;
      showToast('Item saved & synced!');
    } catch (err) { showToast(err?.message || 'Save failed'); }
  });

  document.getElementById('modal-adjust-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(e.target).entries());
    try {
      await adjustStock(state.user.uid, state.activeBizId, state.modal.product.id, data.delta, data.note);
      state.modal = null;
      showToast('Stock adjusted!');
    } catch (err) { showToast(err?.message || 'Adjust failed'); }
  });

  document.getElementById('modal-settle-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(e.target).entries());
    const p = state.modal.party;
    try {
      await recordPaymentOrReceipt(state.user.uid, state.activeBizId, {
        isReceiptFromCustomer: p.partyType === 'CUSTOMER',
        partyId: p.id,
        ...data
      });
      state.modal = null;
      showToast('Settlement saved!');
    } catch (err) { showToast(err?.message || 'Failed'); }
  });

  document.getElementById('modal-expense-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      await recordExpense(state.user.uid, state.activeBizId, Object.fromEntries(new FormData(e.target).entries()));
      state.modal = null;
      showToast('Expense recorded!');
    } catch (err) { showToast(err?.message || 'Failed'); }
  });

  document.getElementById('modal-transfer-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      await recordCashBankTransfer(state.user.uid, state.activeBizId, Object.fromEntries(new FormData(e.target).entries()));
      state.modal = null;
      showToast('Transfer recorded!');
    } catch (err) { showToast(err?.message || 'Failed'); }
  });

  document.getElementById('modal-bank-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      await addBankAccount(state.user.uid, state.activeBizId, Object.fromEntries(new FormData(e.target).entries()));
      state.modal = null;
      showToast('Bank account added!');
    } catch (err) { showToast(err?.message || 'Failed'); }
  });

  // Create Invoice modal dynamic lines
  if (state.modal?.type === 'create_invoice') {
    const draft = state.modal.draft;
    const isSale = state.modal.invoiceType === 'SALE';
    document.getElementById('inv-num-input')?.addEventListener('input', (e) => { draft.invoiceNumber = e.target.value; });
    document.getElementById('inv-date-input')?.addEventListener('change', (e) => { draft.dateStr = e.target.value; });
    document.getElementById('inv-party-select')?.addEventListener('change', (e) => { draft.partyId = e.target.value; });
    document.getElementById('inv-gst-chk')?.addEventListener('change', (e) => { draft.isGstBill = e.target.checked; render(); });
    document.getElementById('inv-inter-chk')?.addEventListener('change', (e) => { draft.isInterState = e.target.checked; render(); });
    document.getElementById('inv-pay-mode')?.addEventListener('change', (e) => {
      draft.paymentMode = e.target.value;
      draft.paidTouched = false;
      render();
    });
    document.getElementById('inv-paid-input')?.addEventListener('input', (e) => {
      draft.paidAmount = e.target.value;
      draft.paidTouched = true;
    });
    document.getElementById('inv-bank-select')?.addEventListener('change', (e) => {
      draft.bankAccountId = e.target.value;
    });
    document.getElementById('inv-notes-input')?.addEventListener('input', (e) => { draft.notes = e.target.value; });

    document.getElementById('btn-add-inv-line')?.addEventListener('click', () => {
      const p = state.products[0];
      if (!p) return;
      draft.items.push({
        productId: p.id,
        quantity: 1,
        rate: isSale ? (p.salePrice || 0) : (p.purchasePrice || 0),
        discountAmount: 0,
        gstPercent: p.gstPercent || 0
      });
      render();
    });

    document.querySelectorAll('.inv-line-prod').forEach((el) => {
      el.addEventListener('change', (e) => {
        const idx = Number(el.dataset.idx);
        const p = state.products.find((x) => x.id === e.target.value);
        if (p) {
          draft.items[idx].productId = p.id;
          draft.items[idx].rate = isSale ? (p.salePrice || 0) : (p.purchasePrice || 0);
          draft.items[idx].gstPercent = p.gstPercent || 0;
          render();
        }
      });
    });
    document.querySelectorAll('.inv-line-qty').forEach((el) => {
      el.addEventListener('change', (e) => { draft.items[Number(el.dataset.idx)].quantity = Number(e.target.value) || 0; render(); });
    });
    document.querySelectorAll('.inv-line-rate').forEach((el) => {
      el.addEventListener('change', (e) => { draft.items[Number(el.dataset.idx)].rate = Number(e.target.value) || 0; render(); });
    });
    document.querySelectorAll('.inv-line-disc').forEach((el) => {
      el.addEventListener('change', (e) => { draft.items[Number(el.dataset.idx)].discountAmount = Number(e.target.value) || 0; render(); });
    });
    document.querySelectorAll('.inv-line-gst').forEach((el) => {
      el.addEventListener('change', (e) => { draft.items[Number(el.dataset.idx)].gstPercent = Number(e.target.value) || 0; render(); });
    });
    document.querySelectorAll('.inv-line-del').forEach((el) => {
      el.addEventListener('click', () => {
        if (draft.items.length > 1) {
          draft.items.splice(Number(el.dataset.idx), 1);
          render();
        }
      });
    });

    document.getElementById('modal-invoice-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const dateStr = document.getElementById('inv-date-input')?.value || draft.dateStr;
      const invoiceDateEpoch = fromInputDateValue(dateStr);
      const editingId = state.modal.editingInvoiceId;
      try {
        let invId = editingId;
        if (editingId) {
          await updateInvoiceAtomic(state.user.uid, state.activeBizId, {
            invoiceId: editingId,
            invoiceNumber: document.getElementById('inv-num-input').value,
            invoiceDateEpoch,
            partyId: document.getElementById('inv-party-select').value,
            isGstBill: document.getElementById('inv-gst-chk').checked,
            isInterState: document.getElementById('inv-inter-chk').checked,
            items: draft.items,
            paidAmount: Number(document.getElementById('inv-paid-input').value) || 0,
            paymentMode: document.getElementById('inv-pay-mode').value,
            bankAccountId: document.getElementById('inv-bank-select').value,
            notes: document.getElementById('inv-notes-input').value
          });
        } else {
          invId = await saveInvoiceAtomic(state.user.uid, state.activeBizId, {
            invoiceType: state.modal.invoiceType,
            invoiceNumber: document.getElementById('inv-num-input').value,
            invoiceDateEpoch,
            partyId: document.getElementById('inv-party-select').value,
            isGstBill: document.getElementById('inv-gst-chk').checked,
            isInterState: document.getElementById('inv-inter-chk').checked,
            items: draft.items,
            paidAmount: Number(document.getElementById('inv-paid-input').value) || 0,
            paymentMode: document.getElementById('inv-pay-mode').value,
            bankAccountId: document.getElementById('inv-bank-select').value,
            notes: document.getElementById('inv-notes-input').value
          });
        }
        state.modal = null;
        state.route = 'invoices';
        state.selectedInvoiceId = invId;
        showToast(editingId ? 'Invoice updated & synced!' : 'Invoice saved & synced to Cloud!');
      } catch (err) { showToast(err?.message || 'Failed saving invoice'); }
    });
  }
}

function render() {
  const active = document.activeElement;
  const activeId = active && active.id ? active.id : null;
  let selStart = null;
  let selEnd = null;
  if (activeId && typeof active.selectionStart === 'number') {
    selStart = active.selectionStart;
    selEnd = active.selectionEnd;
  }

  root.innerHTML = renderApp();
  bindEvents();

  if (activeId) {
    const nextEl = document.getElementById(activeId);
    if (nextEl && typeof nextEl.focus === 'function') {
      nextEl.focus({ preventScroll: true });
      if (selStart !== null && typeof nextEl.setSelectionRange === 'function') {
        try { nextEl.setSelectionRange(selStart, selEnd ?? selStart); } catch (_) {}
      }
    }
  }
}

render();
