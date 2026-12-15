import {
  computeLineItem,
  computeNewWeightedAverageCost,
  round2
} from './accounting.js';

const LOCAL_STORAGE_KEY = 'md_business_manager_pc_vault_v1';

function randomId(prefix, len = 12) {
  const chars = 'abcdefghijklmnopqrstuvwxyz0123456789';
  let out = '';
  for (let i = 0; i < len; i++) {
    out += chars[Math.floor(Math.random() * chars.length)];
  }
  return `${prefix}_${out}`;
}

function emptyVault() {
  return {
    version: 1,
    profile: null,
    businesses: {},
    bankAccounts: {},
    parties: {},
    products: {},
    invoices: {},
    transactions: {},
    stockMovements: {},
    expenses: {}
  };
}

function ensureBizMaps(vault, bizId) {
  if (!vault.bankAccounts[bizId]) vault.bankAccounts[bizId] = {};
  if (!vault.parties[bizId]) vault.parties[bizId] = {};
  if (!vault.products[bizId]) vault.products[bizId] = {};
  if (!vault.invoices[bizId]) vault.invoices[bizId] = {};
  if (!vault.transactions[bizId]) vault.transactions[bizId] = {};
  if (!vault.stockMovements[bizId]) vault.stockMovements[bizId] = {};
  if (!vault.expenses[bizId]) vault.expenses[bizId] = {};
}

let cachedVault = null;
let loadPromise = null;
const listeners = new Set();

function notifyAll() {
  for (const fn of [...listeners]) {
    try { fn(); } catch (_) {}
  }
}

async function getVault() {
  if (cachedVault) return cachedVault;
  if (!loadPromise) {
    loadPromise = (async () => {
      let raw = null;
      try {
        if (typeof window !== 'undefined' && window.mdDesktop?.readLocalVault) {
          raw = await window.mdDesktop.readLocalVault();
        }
      } catch (_) {}
      if (!raw && typeof localStorage !== 'undefined') {
        try { raw = localStorage.getItem(LOCAL_STORAGE_KEY); } catch (_) {}
      }
      if (raw) {
        try {
          const parsed = JSON.parse(raw);
          cachedVault = { ...emptyVault(), ...parsed };
        } catch (_) {
          cachedVault = emptyVault();
        }
      } else {
        cachedVault = emptyVault();
      }
      return cachedVault;
    })();
  }
  return loadPromise;
}

async function saveVault(vault) {
  cachedVault = vault;
  const serialized = JSON.stringify(vault, null, 2);
  if (typeof window !== 'undefined' && window.mdDesktop?.writeLocalVault) {
    await window.mdDesktop.writeLocalVault(serialized);
  }
  if (typeof localStorage !== 'undefined') {
    try { localStorage.setItem(LOCAL_STORAGE_KEY, serialized); } catch (_) {}
  }
  notifyAll();
}

function subscribe(emitFn) {
  let active = true;
  const run = async () => {
    if (!active) return;
    const v = await getVault();
    if (active) emitFn(v);
  };
  listeners.add(run);
  run();
  return () => {
    active = false;
    listeners.delete(run);
  };
}

export function observeUserProfile(uid, onData) {
  return subscribe((v) => {
    onData(v.profile || {
      id: uid,
      userId: uid,
      displayName: 'Business Owner',
      email: 'Offline PC Vault',
      activeBusinessId: Object.keys(v.businesses)[0] || '',
      preferredLanguage: 'en'
    });
  });
}

export function observeBusinesses(_uid, onData) {
  return subscribe((v) => {
    onData(Object.values(v.businesses || {}));
  });
}

export function observeBankAccounts(_uid, bizId, onData) {
  return subscribe((v) => {
    onData(Object.values((v.bankAccounts && v.bankAccounts[bizId]) || {}));
  });
}

export function observeParties(_uid, bizId, onData) {
  return subscribe((v) => {
    const list = Object.values((v.parties && v.parties[bizId]) || {}).sort((a, b) =>
      (a.name || '').toLowerCase().localeCompare((b.name || '').toLowerCase())
    );
    onData(list);
  });
}

export function observeProducts(_uid, bizId, onData) {
  return subscribe((v) => {
    const list = Object.values((v.products && v.products[bizId]) || {}).sort((a, b) =>
      (a.name || '').toLowerCase().localeCompare((b.name || '').toLowerCase())
    );
    onData(list);
  });
}

export function observeInvoices(_uid, bizId, onData) {
  return subscribe((v) => {
    const list = Object.values((v.invoices && v.invoices[bizId]) || {}).sort(
      (a, b) => (b.invoiceDateEpoch || 0) - (a.invoiceDateEpoch || 0)
    );
    onData(list);
  });
}

export function observeTransactions(_uid, bizId, onData) {
  return subscribe((v) => {
    const list = Object.values((v.transactions && v.transactions[bizId]) || {}).sort(
      (a, b) => (b.txDateEpoch || 0) - (a.txDateEpoch || 0)
    );
    onData(list);
  });
}

export function observeStockMovements(_uid, bizId, onData) {
  return subscribe((v) => {
    const list = Object.values((v.stockMovements && v.stockMovements[bizId]) || {}).sort(
      (a, b) => (b.movementDateEpoch || 0) - (a.movementDateEpoch || 0)
    );
    onData(list);
  });
}

export function observeExpenses(_uid, bizId, onData) {
  return subscribe((v) => {
    const list = Object.values((v.expenses && v.expenses[bizId]) || {}).sort(
      (a, b) => (b.expenseDateEpoch || 0) - (a.expenseDateEpoch || 0)
    );
    onData(list);
  });
}

export async function ensureUserProfile(uid, displayName, email) {
  const v = await getVault();
  if (v.profile) return v.profile;
  const now = Date.now();
  const safeName = (displayName || '').trim().slice(0, 100) || 'Business Owner';
  v.profile = {
    id: uid,
    userId: uid,
    displayName: safeName,
    email: (email || 'Offline PC Vault').trim().slice(0, 160),
    activeBusinessId: Object.keys(v.businesses)[0] || '',
    preferredLanguage: 'en',
    createdAt: now,
    updatedAt: now
  };
  await saveVault(v);
  return v.profile;
}

export async function updateLanguagePreference(uid, languageCode) {
  const v = await getVault();
  if (!v.profile) await ensureUserProfile(uid, 'Business Owner', 'Offline PC Vault');
  v.profile.preferredLanguage = languageCode === 'hi' ? 'hi' : 'en';
  v.profile.updatedAt = Date.now();
  await saveVault(v);
}

export async function switchActiveBusiness(uid, businessId) {
  const v = await getVault();
  if (!v.profile) await ensureUserProfile(uid, 'Business Owner', 'Offline PC Vault');
  v.profile.activeBusinessId = businessId;
  v.profile.updatedAt = Date.now();
  await saveVault(v);
}

export async function createBusiness(uid, {
  name,
  businessType = 'Wholesale & Retail',
  gstin = '',
  phone = '',
  address = '',
  openingCash = 0,
  openingBankName = 'Primary Bank Account',
  openingBankBalance = 0
}) {
  const v = await getVault();
  const bizId = randomId('biz', 12);
  const bankId = randomId('bank', 10);
  const now = Date.now();
  const safeBankName = (openingBankName || '').trim().slice(0, 100) || 'Primary Bank Account';
  const safeCash = round2(Math.max(0, Number(openingCash) || 0));
  const safeBank = round2(Math.max(0, Number(openingBankBalance) || 0));

  v.businesses[bizId] = {
    id: bizId,
    userId: uid,
    name: (name || '').trim().slice(0, 120) || 'MD Enterprises',
    businessType: (businessType || '').trim().slice(0, 80),
    gstin: (gstin || '').trim().toUpperCase().slice(0, 32),
    phone: (phone || '').trim().slice(0, 32),
    address: (address || '').trim().slice(0, 300),
    cashBalance: safeCash,
    totalBankBalance: safeBank,
    saleInvoiceCounter: 1,
    purchaseInvoiceCounter: 1,
    saleInvoicePrefix: 'INV-',
    purchaseInvoicePrefix: 'PUR-',
    defaultGstBill: true,
    defaultInterState: false,
    defaultPaperFormat: 'A4',
    defaultInvoiceTerms: '',
    showBankOnInvoice: true,
    showSignatureOnInvoice: true,
    createdAt: now,
    updatedAt: now
  };
  ensureBizMaps(v, bizId);
  v.bankAccounts[bizId][bankId] = {
    id: bankId,
    userId: uid,
    businessId: bizId,
    bankName: safeBankName,
    accountLast4: '',
    ifsc: '',
    openingBalance: safeBank,
    currentBalance: safeBank,
    isDefault: true,
    createdAt: now,
    updatedAt: now
  };
  if (!v.profile) await ensureUserProfile(uid, 'Business Owner', 'Offline PC Vault');
  v.profile.activeBusinessId = bizId;
  v.profile.updatedAt = now;
  await saveVault(v);
  return bizId;
}

export async function updateBusinessProfile(_uid, biz) {
  const v = await getVault();
  const cur = v.businesses[biz.id];
  if (!cur) throw new Error('Business not found');
  v.businesses[biz.id] = {
    ...cur,
    name: (biz.name || '').trim().slice(0, 120) || 'MD Enterprises',
    businessType: (biz.businessType || '').trim().slice(0, 80),
    gstin: (biz.gstin || '').trim().toUpperCase().slice(0, 32),
    phone: (biz.phone || '').trim().slice(0, 32),
    address: (biz.address || '').trim().slice(0, 300),
    email: (biz.email || '').trim().slice(0, 160),
    panNumber: (biz.panNumber || '').trim().toUpperCase().slice(0, 20),
    tdsTcs: (biz.tdsTcs || '').trim().slice(0, 120),
    industryType: (biz.industryType || '').trim().slice(0, 80),
    msmeNumber: (biz.msmeNumber || '').trim().slice(0, 60),
    website: (biz.website || '').trim().slice(0, 160),
    extraDetails: (biz.extraDetails || '').trim().slice(0, 300),
    financialYearClosed: (biz.financialYearClosed || '').trim().slice(0, 40),
    logoBase64: (biz.logoBase64 || '').slice(0, 150000),
    updatedAt: Date.now()
  };
  await saveVault(v);
}

export async function updateInvoiceSettings(_uid, biz) {
  const v = await getVault();
  const cur = v.businesses[biz.id];
  if (!cur) throw new Error('Business not found');
  const paper = biz.defaultPaperFormat === 'THERMAL_80MM' ? 'THERMAL_80MM' : 'A4';
  const discType = biz.discountType === 'BEFORE_TAX' ? 'BEFORE_TAX' : 'AFTER_TAX';
  const currency = ['INR', 'USD', 'EUR', 'AED'].includes(biz.invoiceCurrency) ? biz.invoiceCurrency : 'INR';

  v.businesses[biz.id] = {
    ...cur,
    saleInvoicePrefix: (biz.saleInvoicePrefix || '').trim().slice(0, 16) || 'INV-',
    purchaseInvoicePrefix: (biz.purchaseInvoicePrefix || '').trim().slice(0, 16) || 'PUR-',
    saleInvoiceCounter: Math.max(1, Math.floor(Number(biz.saleInvoiceCounter) || 1)),
    purchaseInvoiceCounter: Math.max(1, Math.floor(Number(biz.purchaseInvoiceCounter) || 1)),
    defaultGstBill: Boolean(biz.defaultGstBill),
    defaultInterState: Boolean(biz.defaultInterState),
    defaultPaperFormat: paper,
    defaultInvoiceTerms: (biz.defaultInvoiceTerms || '').trim().slice(0, 500),
    showBankOnInvoice: biz.showBankOnInvoice !== false,
    showSignatureOnInvoice: biz.showSignatureOnInvoice !== false,
    invoiceThemeStyle: (biz.invoiceThemeStyle || '').trim().slice(0, 32) || 'Classic',
    invoiceThemeColor: (biz.invoiceThemeColor || '').trim().slice(0, 16) || '#C9A227',
    ewayBillEnabled: Boolean(biz.ewayBillEnabled),
    gspUsername: (biz.gspUsername || '').trim().slice(0, 120),
    showPhoneOnInvoice: biz.showPhoneOnInvoice !== false,
    invoicePhone: (biz.invoicePhone || '').trim().slice(0, 32),
    showEmailOnInvoice: biz.showEmailOnInvoice !== false,
    invoiceEmail: (biz.invoiceEmail || '').trim().slice(0, 160),
    signatureText: (biz.signatureText || '').trim().slice(0, 80),
    signatureBase64: (biz.signatureBase64 || '').slice(0, 150000),
    invoiceBankAccountId: (biz.invoiceBankAccountId || '').trim().slice(0, 128),
    paymentUpiId: (biz.paymentUpiId || '').trim().slice(0, 120),
    discountType: discType,
    invoiceCustomFields: (biz.invoiceCustomFields || '').trim().slice(0, 240),
    invoiceColumns: (biz.invoiceColumns || '').trim().slice(0, 160),
    partyCustomFields: (biz.partyCustomFields || '').trim().slice(0, 240),
    showPartyBalanceOnInvoice: biz.showPartyBalanceOnInvoice !== false,
    showItemDescriptionOnInvoice: Boolean(biz.showItemDescriptionOnInvoice),
    enableFreeQuantity: Boolean(biz.enableFreeQuantity),
    invoiceCurrency: currency,
    autoPrintOnSave: Boolean(biz.autoPrintOnSave),
    shareIncludePdf: biz.shareIncludePdf !== false,
    shareIncludePaymentNote: biz.shareIncludePaymentNote !== false,
    updatedAt: Date.now()
  };
  await saveVault(v);
}

export async function saveParty(uid, bizId, party) {
  const v = await getVault();
  ensureBizMaps(v, bizId);
  const isCreate = !party.id;
  const partyId = isCreate ? randomId('pty', 12) : party.id;
  const now = Date.now();
  const prefix = party.partyType === 'SUPPLIER' ? 'SUP' : 'CUS';
  const partyCode = (party.partyCode || '').trim() || `${prefix}-${Math.floor(1000 + Math.random() * 9000)}`;

  if (isCreate) {
    const openBal = round2(Number(party.openingBalance) || 0);
    v.parties[bizId][partyId] = {
      id: partyId,
      userId: uid,
      businessId: bizId,
      partyType: party.partyType === 'SUPPLIER' ? 'SUPPLIER' : 'CUSTOMER',
      partyCode: partyCode.slice(0, 40),
      name: (party.name || '').trim().slice(0, 120),
      contactPerson: (party.contactPerson || '').trim().slice(0, 120),
      businessName: (party.businessName || '').trim().slice(0, 120),
      mobile: (party.mobile || '').trim().slice(0, 32),
      whatsapp: (party.whatsapp || '').trim().slice(0, 32),
      address: (party.address || '').trim().slice(0, 300),
      gstin: (party.gstin || '').trim().toUpperCase().slice(0, 32),
      openingBalance: openBal,
      currentBalance: openBal,
      totalVolume: 0,
      totalSettled: 0,
      notes: (party.notes || '').trim().slice(0, 500),
      createdAt: now,
      updatedAt: now
    };
  } else {
    const cur = v.parties[bizId][partyId] || {};
    v.parties[bizId][partyId] = {
      ...cur,
      name: (party.name || '').trim().slice(0, 120),
      contactPerson: (party.contactPerson || '').trim().slice(0, 120),
      businessName: (party.businessName || '').trim().slice(0, 120),
      mobile: (party.mobile || '').trim().slice(0, 32),
      whatsapp: (party.whatsapp || '').trim().slice(0, 32),
      address: (party.address || '').trim().slice(0, 300),
      gstin: (party.gstin || '').trim().toUpperCase().slice(0, 32),
      notes: (party.notes || '').trim().slice(0, 500),
      updatedAt: now
    };
  }
  await saveVault(v);
  return partyId;
}

export async function deletePartyWithSafeguard(_uid, bizId, party) {
  const v = await getVault();
  ensureBizMaps(v, bizId);
  const hasInv = Object.values(v.invoices[bizId]).some((i) => i.partyId === party.id);
  const hasTx = Object.values(v.transactions[bizId]).some((t) => t.partyId === party.id);
  if (hasInv || hasTx) {
    throw new Error(`Cannot delete ${party.name} because linked invoices or transactions exist.`);
  }
  delete v.parties[bizId][party.id];
  await saveVault(v);
}

export async function saveProduct(uid, bizId, product) {
  const v = await getVault();
  ensureBizMaps(v, bizId);
  const isCreate = !product.id;
  const prodId = isCreate ? randomId('prd', 12) : product.id;
  const now = Date.now();
  const safeCode = ((product.code || '').trim() || `SKU-${Math.floor(1000 + Math.random() * 9000)}`).slice(0, 60);
  const safeOpen = Math.max(0, Number(product.openingStock) || 0);
  const safePurchase = round2(Math.max(0, Number(product.purchasePrice) || 0));
  const safeSale = round2(Math.max(0, Number(product.salePrice) || 0));
  const safeGst = Math.min(100, Math.max(0, Number(product.gstPercent) || 0));
  const safeThreshold = Math.max(0, Number(product.lowStockThreshold) || 0);

  if (isCreate) {
    const stockVal = round2(safeOpen * safePurchase);
    v.products[bizId][prodId] = {
      id: prodId,
      userId: uid,
      businessId: bizId,
      code: safeCode,
      name: (product.name || '').trim().slice(0, 140),
      category: ((product.category || '').trim() || 'General').slice(0, 80),
      unit: ((product.unit || '').trim() || 'Pcs').slice(0, 30),
      purchasePrice: safePurchase,
      avgCostPrice: safePurchase,
      salePrice: safeSale,
      gstPercent: safeGst,
      openingStock: safeOpen,
      currentStock: safeOpen,
      lowStockThreshold: safeThreshold,
      stockValue: stockVal,
      createdAt: now,
      updatedAt: now
    };
    if (safeOpen > 0) {
      const movId = randomId('mov', 12);
      v.stockMovements[bizId][movId] = {
        id: movId,
        userId: uid,
        businessId: bizId,
        productId: prodId,
        productName: (product.name || '').trim().slice(0, 140),
        movementType: 'OPENING',
        quantityDelta: safeOpen,
        unitCost: safePurchase,
        balanceAfter: safeOpen,
        referenceId: prodId,
        note: 'Opening stock',
        movementDateEpoch: now,
        createdAt: now,
        updatedAt: now
      };
    }
  } else {
    const cur = v.products[bizId][prodId] || {};
    const curStock = Number(cur.currentStock) || 0;
    const nextAvg = (cur.avgCostPrice || 0) <= 0 || Math.abs((cur.avgCostPrice || 0) - (cur.purchasePrice || 0)) < 0.01
      ? safePurchase
      : cur.avgCostPrice;
    v.products[bizId][prodId] = {
      ...cur,
      code: safeCode,
      name: (product.name || '').trim().slice(0, 140),
      category: ((product.category || '').trim() || 'General').slice(0, 80),
      unit: ((product.unit || '').trim() || 'Pcs').slice(0, 30),
      purchasePrice: safePurchase,
      avgCostPrice: nextAvg,
      salePrice: safeSale,
      gstPercent: safeGst,
      lowStockThreshold: safeThreshold,
      stockValue: round2(curStock * nextAvg),
      updatedAt: now
    };
  }
  await saveVault(v);
  return prodId;
}

export async function adjustStock(uid, bizId, productId, deltaQty, note) {
  const v = await getVault();
  ensureBizMaps(v, bizId);
  const prod = v.products[bizId][productId];
  if (!prod) throw new Error('Product not found');
  const nextStock = round2((prod.currentStock || 0) + Number(deltaQty));
  if (nextStock < 0) {
    throw new Error(`Insufficient stock for ${prod.name}. Available: ${prod.currentStock}`);
  }
  const now = Date.now();
  prod.currentStock = nextStock;
  prod.stockValue = round2(nextStock * (prod.avgCostPrice || 0));
  prod.updatedAt = now;

  const movId = randomId('mov', 12);
  v.stockMovements[bizId][movId] = {
    id: movId,
    userId: uid,
    businessId: bizId,
    productId: prod.id,
    productName: prod.name,
    movementType: 'ADJUSTMENT',
    quantityDelta: round2(Number(deltaQty)),
    unitCost: prod.avgCostPrice || 0,
    balanceAfter: nextStock,
    referenceId: productId,
    note: ((note || '').trim() || 'Manual stock adjustment').slice(0, 300),
    movementDateEpoch: now,
    createdAt: now,
    updatedAt: now
  };
  await saveVault(v);
}

export async function deleteProduct(_uid, bizId, productId) {
  if (!productId) throw new Error('Product ID is required.');
  const v = await getVault();
  ensureBizMaps(v, bizId);
  for (const [mid, mov] of Object.entries(v.stockMovements[bizId])) {
    if (mov.productId === productId) delete v.stockMovements[bizId][mid];
  }
  delete v.products[bizId][productId];
  await saveVault(v);
}

export async function saveInvoiceAtomic(uid, bizId, {
  invoiceType,
  invoiceNumber,
  invoiceDateEpoch = Date.now(),
  partyId,
  isGstBill = true,
  isInterState = false,
  items = [],
  paidAmount = 0,
  paymentMode = 'CASH',
  bankAccountId = '',
  notes = ''
}) {
  if (!items.length) throw new Error('Invoice must contain at least one item.');
  const cleanNumber = (invoiceNumber || '').trim().slice(0, 60);
  if (!cleanNumber) throw new Error('Invoice number is required.');

  const v = await getVault();
  ensureBizMaps(v, bizId);
  const dup = Object.values(v.invoices[bizId]).some(
    (inv) => inv.invoiceNumber === cleanNumber && inv.invoiceType === invoiceType && inv.status === 'ACTIVE'
  );
  if (dup) throw new Error(`Duplicate invoice number: ${cleanNumber}`);

  const biz = v.businesses[bizId];
  if (!biz) throw new Error('Business not found');
  const party = v.parties[bizId][partyId];
  if (!party) throw new Error('Selected party not found');
  const expectedType = invoiceType === 'SALE' ? 'CUSTOMER' : 'SUPPLIER';
  if (party.partyType !== expectedType) {
    throw new Error(`Party type mismatch: expected ${expectedType}`);
  }

  const useBank = paymentMode === 'BANK' && bankAccountId && Number(paidAmount) > 0;
  const bankAccount = useBank ? v.bankAccounts[bizId][bankAccountId] || null : null;
  const invId = randomId('inv', 12);
  const safeEpoch = Math.floor(Number(invoiceDateEpoch) || Date.now());
  const now = Date.now();

  const distinctProductIds = [...new Set(items.map((i) => i.productId))];
  for (const pid of distinctProductIds) {
    if (!v.products[bizId][pid]) throw new Error(`Product ${pid} not found`);
  }

  let totalCogs = 0;
  const finalizedItems = [];
  const stockMovementsToAdd = [];

  for (const pid of distinctProductIds) {
    const prod = v.products[bizId][pid];
    const lineGroup = items.filter((i) => i.productId === pid);
    const totalQty = lineGroup.reduce((s, i) => s + (Number(i.quantity) || 0), 0);

    if (invoiceType === 'SALE') {
      if ((prod.currentStock || 0) < totalQty) {
        throw new Error(`Insufficient stock for ${prod.name}: available ${prod.currentStock}, requested ${totalQty}`);
      }
      const nextStock = round2((prod.currentStock || 0) - totalQty);
      const nextVal = round2(nextStock * (prod.avgCostPrice || 0));
      prod.currentStock = nextStock;
      prod.stockValue = nextVal;
      prod.updatedAt = now;

      for (const raw of lineGroup) {
        const computed = computeLineItem({
          productId: prod.id,
          productCode: prod.code,
          productName: prod.name,
          unit: raw.unit || prod.unit,
          quantity: raw.quantity,
          rate: raw.rate,
          discountAmount: raw.discountAmount,
          gstPercent: raw.gstPercent,
          isGstBill,
          costAtSale: prod.avgCostPrice || 0
        });
        totalCogs += round2((prod.avgCostPrice || 0) * (Number(raw.quantity) || 0));
        finalizedItems.push(computed);
      }

      const movId = randomId('mov', 12);
      stockMovementsToAdd.push([movId, {
        id: movId,
        userId: uid,
        businessId: bizId,
        productId: prod.id,
        productName: prod.name,
        movementType: 'STOCK_OUT',
        quantityDelta: round2(-totalQty),
        unitCost: prod.avgCostPrice || 0,
        balanceAfter: nextStock,
        referenceId: invId,
        note: `Sale ${cleanNumber} to ${party.name}`.slice(0, 300),
        movementDateEpoch: safeEpoch,
        createdAt: now,
        updatedAt: now
      }]);
    } else {
      let runningQty = prod.currentStock || 0;
      let runningAvg = prod.avgCostPrice || 0;
      let latestPurchaseRate = prod.purchasePrice || 0;

      for (const raw of lineGroup) {
        const computed = computeLineItem({
          productId: prod.id,
          productCode: prod.code,
          productName: prod.name,
          unit: raw.unit || prod.unit,
          quantity: raw.quantity,
          rate: raw.rate,
          discountAmount: raw.discountAmount,
          gstPercent: raw.gstPercent,
          isGstBill,
          costAtSale: raw.rate
        });
        const q = Number(raw.quantity) || 0;
        const netUnitCost = q > 0
          ? Math.max(0, (q * (Number(raw.rate) || 0) - (Number(raw.discountAmount) || 0)) / q)
          : Number(raw.rate) || 0;
        runningAvg = computeNewWeightedAverageCost(runningQty, runningAvg, q, netUnitCost);
        runningQty = round2(runningQty + q);
        latestPurchaseRate = round2(netUnitCost);
        finalizedItems.push(computed);
      }

      prod.purchasePrice = latestPurchaseRate;
      prod.avgCostPrice = runningAvg;
      prod.currentStock = runningQty;
      prod.stockValue = round2(runningQty * runningAvg);
      prod.updatedAt = now;

      const movId = randomId('mov', 12);
      stockMovementsToAdd.push([movId, {
        id: movId,
        userId: uid,
        businessId: bizId,
        productId: prod.id,
        productName: prod.name,
        movementType: 'STOCK_IN',
        quantityDelta: round2(totalQty),
        unitCost: latestPurchaseRate,
        balanceAfter: runningQty,
        referenceId: invId,
        note: `Purchase ${cleanNumber} from ${party.name}`.slice(0, 300),
        movementDateEpoch: safeEpoch,
        createdAt: now,
        updatedAt: now
      }]);
    }
  }

  const subtotal = round2(finalizedItems.reduce((s, i) => s + i.quantity * i.rate, 0));
  const totalDiscount = round2(finalizedItems.reduce((s, i) => s + i.discountAmount, 0));
  const totalGst = round2(finalizedItems.reduce((s, i) => s + i.gstAmount, 0));
  const grandTotal = round2(finalizedItems.reduce((s, i) => s + i.lineTotal, 0));
  const effectivePaid = paymentMode === 'CREDIT' ? 0 : Math.min(grandTotal, Math.max(0, Number(paidAmount) || 0));
  const remaining = round2(Math.max(0, grandTotal - effectivePaid));
  const effectiveMode = effectivePaid <= 0 ? 'CREDIT' : paymentMode;

  if (effectivePaid > 0) {
    const sign = invoiceType === 'SALE' ? 1 : -1;
    if (effectiveMode === 'CASH') {
      biz.cashBalance = round2((biz.cashBalance || 0) + sign * effectivePaid);
    } else if (effectiveMode === 'BANK' && bankAccount) {
      bankAccount.currentBalance = round2((bankAccount.currentBalance || 0) + sign * effectivePaid);
      bankAccount.updatedAt = now;
      biz.totalBankBalance = round2((biz.totalBankBalance || 0) + sign * effectivePaid);
    }
  }

  biz.saleInvoiceCounter = invoiceType === 'SALE' ? Math.floor((biz.saleInvoiceCounter || 1) + 1) : Math.floor(biz.saleInvoiceCounter || 1);
  biz.purchaseInvoiceCounter = invoiceType === 'PURCHASE' ? Math.floor((biz.purchaseInvoiceCounter || 1) + 1) : Math.floor(biz.purchaseInvoiceCounter || 1);
  biz.updatedAt = now;

  party.currentBalance = round2((party.currentBalance || 0) + remaining);
  party.totalVolume = round2((party.totalVolume || 0) + grandTotal);
  party.totalSettled = round2((party.totalSettled || 0) + effectivePaid);
  party.updatedAt = now;

  v.invoices[bizId][invId] = {
    id: invId,
    userId: uid,
    businessId: bizId,
    invoiceType,
    invoiceNumber: cleanNumber,
    invoiceDateEpoch: safeEpoch,
    partyId: party.id,
    partyName: party.name,
    partyMobile: party.mobile || '',
    isGstBill: Boolean(isGstBill),
    isInterState: Boolean(isInterState),
    items: finalizedItems,
    subtotal,
    totalDiscount,
    totalGst,
    grandTotal,
    paidAmount: effectivePaid,
    remainingAmount: remaining,
    cogsTotal: round2(totalCogs),
    paymentMode: effectiveMode,
    bankAccountId: bankAccount ? bankAccount.id : '',
    source: 'MANUAL',
    status: 'ACTIVE',
    notes: (notes || '').trim().slice(0, 500),
    createdAt: now,
    updatedAt: now
  };

  for (const [movId, payload] of stockMovementsToAdd) {
    v.stockMovements[bizId][movId] = payload;
  }

  const txId = randomId('tx', 12);
  v.transactions[bizId][txId] = {
    id: txId,
    userId: uid,
    businessId: bizId,
    txType: invoiceType,
    referenceId: invId,
    partyId: party.id,
    partyName: party.name,
    bankAccountId: bankAccount ? bankAccount.id : '',
    category: invoiceType === 'SALE' ? 'Sales Bill' : 'Purchase Bill',
    amount: grandTotal,
    paymentMode: effectiveMode,
    note: `${cleanNumber} • Paid ₹${Math.round(effectivePaid)} / Bal ₹${Math.round(remaining)}`.slice(0, 500),
    txDateEpoch: safeEpoch,
    createdAt: now,
    updatedAt: now
  };

  await saveVault(v);
  return invId;
}

export async function cancelInvoiceAtomic(uid, bizId, invoiceId, reason = 'Cancelled on Desktop') {
  const v = await getVault();
  ensureBizMaps(v, bizId);
  const inv = v.invoices[bizId][invoiceId];
  if (!inv) throw new Error('Invoice not found');
  if (inv.status !== 'ACTIVE') throw new Error('Invoice is already cancelled.');

  const biz = v.businesses[bizId];
  const party = v.parties[bizId][inv.partyId] || null;
  const useBank = inv.paymentMode === 'BANK' && inv.bankAccountId && (inv.paidAmount || 0) > 0;
  const bankAccount = useBank ? v.bankAccounts[bizId][inv.bankAccountId] || null : null;
  const now = Date.now();
  const isSale = inv.invoiceType === 'SALE';

  const distinctPids = [...new Set((inv.items || []).map((i) => i.productId))];
  for (const pid of distinctPids) {
    const prod = v.products[bizId][pid];
    if (!prod) continue;
    const qty = inv.items.filter((i) => i.productId === pid).reduce((s, i) => s + (i.quantity || 0), 0);
    const delta = isSale ? qty : -qty;
    const nextStock = round2((prod.currentStock || 0) + delta);
    if (nextStock < 0) throw new Error(`Insufficient stock for reversal of ${prod.name}`);

    prod.currentStock = nextStock;
    prod.stockValue = round2(nextStock * (prod.avgCostPrice || 0));
    prod.updatedAt = now;

    const movId = randomId('mov', 12);
    v.stockMovements[bizId][movId] = {
      id: movId,
      userId: uid,
      businessId: bizId,
      productId: prod.id,
      productName: prod.name,
      movementType: 'REVERSAL',
      quantityDelta: delta,
      unitCost: prod.avgCostPrice || 0,
      balanceAfter: nextStock,
      referenceId: inv.id,
      note: `Reversal for cancelled ${inv.invoiceNumber}`.slice(0, 300),
      movementDateEpoch: now,
      createdAt: now,
      updatedAt: now
    };
  }

  if ((inv.paidAmount || 0) > 0) {
    const revSign = isSale ? -1 : 1;
    if (inv.paymentMode === 'CASH') {
      biz.cashBalance = round2((biz.cashBalance || 0) + revSign * inv.paidAmount);
    } else if (bankAccount) {
      bankAccount.currentBalance = round2((bankAccount.currentBalance || 0) + revSign * inv.paidAmount);
      bankAccount.updatedAt = now;
      biz.totalBankBalance = round2((biz.totalBankBalance || 0) + revSign * inv.paidAmount);
    }
    biz.updatedAt = now;
  }

  if (party) {
    party.currentBalance = round2((party.currentBalance || 0) - (inv.remainingAmount || 0));
    party.totalVolume = round2(Math.max(0, (party.totalVolume || 0) - (inv.grandTotal || 0)));
    party.totalSettled = round2(Math.max(0, (party.totalSettled || 0) - (inv.paidAmount || 0)));
    party.updatedAt = now;
  }

  inv.status = 'CANCELLED';
  inv.notes = (reason || 'Cancelled with reversal').slice(0, 500);
  inv.updatedAt = now;

  const txId = randomId('tx', 12);
  v.transactions[bizId][txId] = {
    id: txId,
    userId: uid,
    businessId: bizId,
    txType: 'REVERSAL',
    referenceId: inv.id,
    partyId: inv.partyId,
    partyName: inv.partyName,
    bankAccountId: inv.bankAccountId || '',
    category: 'Invoice Reversal',
    amount: inv.grandTotal || 0,
    paymentMode: inv.paymentMode,
    note: `Cancelled ${inv.invoiceNumber}: ${reason}`.slice(0, 500),
    txDateEpoch: now,
    createdAt: now,
    updatedAt: now
  };

  await saveVault(v);
}

export async function updateInvoiceAtomic(uid, bizId, {
  invoiceId,
  invoiceNumber,
  invoiceDateEpoch = Date.now(),
  partyId,
  isGstBill = true,
  isInterState = false,
  items = [],
  paidAmount = 0,
  paymentMode = 'CASH',
  bankAccountId = '',
  notes = ''
}) {
  if (!invoiceId) throw new Error('Invoice ID is required.');
  if (!items.length) throw new Error('Invoice must contain at least one item.');
  const cleanNumber = (invoiceNumber || '').trim().slice(0, 60);
  if (!cleanNumber) throw new Error('Invoice number is required.');

  const v = await getVault();
  ensureBizMaps(v, bizId);
  const inv = v.invoices[bizId][invoiceId];
  if (!inv) throw new Error('Invoice not found');
  if (inv.status !== 'ACTIVE') throw new Error('Cancelled invoices cannot be edited.');

  const dup = Object.values(v.invoices[bizId]).some(
    (other) => other.id !== invoiceId && other.invoiceNumber === cleanNumber && other.invoiceType === inv.invoiceType && other.status === 'ACTIVE'
  );
  if (dup) throw new Error(`Duplicate invoice number: ${cleanNumber}`);

  const isSale = inv.invoiceType === 'SALE';
  const biz = v.businesses[bizId];
  if (!biz) throw new Error('Business not found');

  const oldParty = v.parties[bizId][inv.partyId] || null;
  const newParty = v.parties[bizId][partyId];
  if (!newParty) throw new Error('Selected party not found');
  const expectedType = isSale ? 'CUSTOMER' : 'SUPPLIER';
  if (newParty.partyType !== expectedType) {
    throw new Error(`Party type mismatch: expected ${expectedType}`);
  }

  const allPids = [...new Set([
    ...(inv.items || []).map((i) => i.productId),
    ...items.map((i) => i.productId)
  ].filter(Boolean))];

  for (const pid of allPids) {
    if (!v.products[bizId][pid] && items.some((i) => i.productId === pid)) {
      throw new Error(`Product ${pid} not found`);
    }
  }

  const now = Date.now();
  const safeEpoch = Math.floor(Number(invoiceDateEpoch) || Date.now());
  let totalCogs = 0;
  const finalizedItems = [];
  const stockMovementsToAdd = [];

  for (const pid of allPids) {
    const prod = v.products[bizId][pid];
    if (!prod) continue;
    const newLinesForPid = items.filter((i) => i.productId === pid);
    const oldLinesForPid = (inv.items || []).filter((i) => i.productId === pid);
    const oldQty = oldLinesForPid.reduce((s, i) => s + (Number(i.quantity) || 0), 0);
    const newQty = newLinesForPid.reduce((s, i) => s + (Number(i.quantity) || 0), 0);

    let finalStock;
    let finalAvgCost;
    let finalPurchasePrice;

    if (isSale) {
      const restoredStock = (prod.currentStock || 0) + oldQty;
      if (restoredStock + 1e-6 < newQty) {
        throw new Error(`Insufficient stock for ${prod.name}: available ${round2(restoredStock)}, requested ${newQty}`);
      }
      finalStock = round2(Math.max(0, restoredStock - newQty));
      finalAvgCost = prod.avgCostPrice || 0;
      finalPurchasePrice = prod.purchasePrice || 0;

      for (const raw of newLinesForPid) {
        const computed = computeLineItem({
          productId: prod.id,
          productCode: prod.code,
          productName: prod.name,
          unit: raw.unit || prod.unit,
          quantity: raw.quantity,
          rate: raw.rate,
          discountAmount: raw.discountAmount,
          gstPercent: raw.gstPercent,
          isGstBill,
          costAtSale: prod.avgCostPrice || 0
        });
        totalCogs += round2((prod.avgCostPrice || 0) * (Number(raw.quantity) || 0));
        finalizedItems.push(computed);
      }
    } else {
      const oldNetCostTotal = oldLinesForPid.reduce((s, i) => (
        s + Math.max(0, (Number(i.quantity) || 0) * (Number(i.rate) || 0) - (Number(i.discountAmount) || 0))
      ), 0);
      const baseStock = (prod.currentStock || 0) - oldQty;
      if (baseStock + newQty < -1e-6) {
        throw new Error(`Insufficient stock for ${prod.name} to reduce purchase quantity.`);
      }
      const prevTotalVal = (prod.currentStock || 0) * (prod.avgCostPrice || 0) - oldNetCostTotal;
      let runningAvg = (baseStock > 0 && prevTotalVal > 0)
        ? round2(prevTotalVal / baseStock)
        : (prod.purchasePrice || 0);
      let wacQty = Math.max(0, baseStock);
      let latestPurchaseRate = newLinesForPid.length === 0 ? runningAvg : (prod.purchasePrice || 0);

      for (const raw of newLinesForPid) {
        const computed = computeLineItem({
          productId: prod.id,
          productCode: prod.code,
          productName: prod.name,
          unit: raw.unit || prod.unit,
          quantity: raw.quantity,
          rate: raw.rate,
          discountAmount: raw.discountAmount,
          gstPercent: raw.gstPercent,
          isGstBill,
          costAtSale: raw.rate
        });
        const q = Number(raw.quantity) || 0;
        const netUnitCost = q > 0
          ? Math.max(0, (q * (Number(raw.rate) || 0) - (Number(raw.discountAmount) || 0)) / q)
          : (Number(raw.rate) || 0);
        runningAvg = computeNewWeightedAverageCost(wacQty, runningAvg, q, netUnitCost);
        wacQty = round2(wacQty + q);
        latestPurchaseRate = round2(netUnitCost);
        finalizedItems.push(computed);
      }

      finalStock = round2(Math.max(0, baseStock + newQty));
      finalAvgCost = runningAvg;
      finalPurchasePrice = latestPurchaseRate;
    }

    const netDelta = round2(finalStock - (prod.currentStock || 0));
    prod.purchasePrice = finalPurchasePrice;
    prod.avgCostPrice = finalAvgCost;
    prod.currentStock = finalStock;
    prod.stockValue = round2(finalStock * finalAvgCost);
    prod.updatedAt = now;

    if (Math.abs(netDelta) > 0.0001) {
      const movId = randomId('mov', 12);
      stockMovementsToAdd.push([movId, {
        id: movId,
        userId: uid,
        businessId: bizId,
        productId: prod.id,
        productName: prod.name,
        movementType: 'ADJUSTMENT',
        quantityDelta: netDelta,
        unitCost: finalAvgCost,
        balanceAfter: finalStock,
        referenceId: inv.id,
        note: `Edited ${cleanNumber}`.slice(0, 300),
        movementDateEpoch: safeEpoch,
        createdAt: now,
        updatedAt: now
      }]);
    }
  }

  const subtotal = round2(finalizedItems.reduce((s, i) => s + i.quantity * i.rate, 0));
  const totalDiscount = round2(finalizedItems.reduce((s, i) => s + i.discountAmount, 0));
  const totalGst = round2(finalizedItems.reduce((s, i) => s + i.gstAmount, 0));
  const grandTotal = round2(finalizedItems.reduce((s, i) => s + i.lineTotal, 0));
  const effectivePaid = paymentMode === 'CREDIT' ? 0 : Math.min(grandTotal, Math.max(0, Number(paidAmount) || 0));
  const remaining = round2(Math.max(0, grandTotal - effectivePaid));
  const effectiveMode = effectivePaid <= 0 ? 'CREDIT' : paymentMode;

  const oldBankId = (inv.paymentMode === 'BANK' && inv.bankAccountId && (inv.paidAmount || 0) > 0) ? inv.bankAccountId : '';
  const newBankId = (effectiveMode === 'BANK' && bankAccountId && effectivePaid > 0) ? bankAccountId : '';
  if ((inv.paidAmount || 0) > 0) {
    const revSign = isSale ? -1 : 1;
    if (inv.paymentMode === 'CASH') {
      biz.cashBalance = round2((biz.cashBalance || 0) + revSign * inv.paidAmount);
    } else if (oldBankId && v.bankAccounts[bizId][oldBankId]) {
      v.bankAccounts[bizId][oldBankId].currentBalance = round2((v.bankAccounts[bizId][oldBankId].currentBalance || 0) + revSign * inv.paidAmount);
      v.bankAccounts[bizId][oldBankId].updatedAt = now;
      biz.totalBankBalance = round2((biz.totalBankBalance || 0) + revSign * inv.paidAmount);
    }
  }

  const resolvedBank = newBankId ? v.bankAccounts[bizId][newBankId] || null : null;
  if (effectivePaid > 0) {
    const newSign = isSale ? 1 : -1;
    if (effectiveMode === 'CASH') {
      biz.cashBalance = round2((biz.cashBalance || 0) + newSign * effectivePaid);
    } else if (resolvedBank) {
      resolvedBank.currentBalance = round2((resolvedBank.currentBalance || 0) + newSign * effectivePaid);
      resolvedBank.updatedAt = now;
      biz.totalBankBalance = round2((biz.totalBankBalance || 0) + newSign * effectivePaid);
    }
  }
  biz.updatedAt = now;

  if (oldParty) {
    oldParty.currentBalance = round2((oldParty.currentBalance || 0) - (inv.remainingAmount || 0));
    oldParty.totalVolume = round2(Math.max(0, (oldParty.totalVolume || 0) - (inv.grandTotal || 0)));
    oldParty.totalSettled = round2(Math.max(0, (oldParty.totalSettled || 0) - (inv.paidAmount || 0)));
    oldParty.updatedAt = now;
  }
  newParty.currentBalance = round2((newParty.currentBalance || 0) + remaining);
  newParty.totalVolume = round2((newParty.totalVolume || 0) + grandTotal);
  newParty.totalSettled = round2((newParty.totalSettled || 0) + effectivePaid);
  newParty.updatedAt = now;

  v.invoices[bizId][invoiceId] = {
    ...inv,
    invoiceNumber: cleanNumber,
    invoiceDateEpoch: safeEpoch,
    partyId: newParty.id,
    partyName: newParty.name,
    partyMobile: newParty.mobile || '',
    isGstBill: Boolean(isGstBill),
    isInterState: Boolean(isInterState),
    items: finalizedItems,
    subtotal,
    totalDiscount,
    totalGst,
    grandTotal,
    paidAmount: effectivePaid,
    remainingAmount: remaining,
    cogsTotal: round2(totalCogs),
    paymentMode: effectiveMode,
    bankAccountId: resolvedBank ? resolvedBank.id : '',
    notes: (notes || '').trim().slice(0, 500),
    updatedAt: now
  };

  for (const [movId, payload] of stockMovementsToAdd) {
    v.stockMovements[bizId][movId] = payload;
  }

  for (const [tid, tx] of Object.entries(v.transactions[bizId])) {
    if (tx.referenceId === invoiceId) delete v.transactions[bizId][tid];
  }
  const txId = randomId('tx', 12);
  v.transactions[bizId][txId] = {
    id: txId,
    userId: uid,
    businessId: bizId,
    txType: isSale ? 'SALE' : 'PURCHASE',
    referenceId: inv.id,
    partyId: newParty.id,
    partyName: newParty.name,
    bankAccountId: resolvedBank ? resolvedBank.id : '',
    category: isSale ? 'Sales Bill' : 'Purchase Bill',
    amount: grandTotal,
    paymentMode: effectiveMode,
    note: `${cleanNumber} • Paid ₹${Math.round(effectivePaid)} / Bal ₹${Math.round(remaining)}`.slice(0, 500),
    txDateEpoch: safeEpoch,
    createdAt: now,
    updatedAt: now
  };

  await saveVault(v);
}

export async function deleteInvoiceAtomic(_uid, bizId, invoiceId) {
  if (!invoiceId) throw new Error('Invoice ID is required.');
  const v = await getVault();
  ensureBizMaps(v, bizId);
  const inv = v.invoices[bizId][invoiceId];
  if (!inv) throw new Error('Invoice not found');

  const now = Date.now();
  if (inv.status === 'ACTIVE') {
    const biz = v.businesses[bizId];
    const party = v.parties[bizId][inv.partyId] || null;
    const useBank = inv.paymentMode === 'BANK' && inv.bankAccountId && (inv.paidAmount || 0) > 0;
    const bankAccount = useBank ? v.bankAccounts[bizId][inv.bankAccountId] || null : null;
    const isSale = inv.invoiceType === 'SALE';

    const distinctPids = [...new Set((inv.items || []).map((i) => i.productId).filter(Boolean))];
    for (const pid of distinctPids) {
      const prod = v.products[bizId][pid];
      if (!prod) continue;
      const qty = (inv.items || []).filter((i) => i.productId === pid).reduce((s, i) => s + (Number(i.quantity) || 0), 0);
      const delta = isSale ? qty : -qty;
      const nextStock = round2((prod.currentStock || 0) + delta);
      if (nextStock < 0) throw new Error(`Insufficient stock for reversal of ${prod.name}`);
      prod.currentStock = nextStock;
      prod.stockValue = round2(nextStock * (prod.avgCostPrice || 0));
      prod.updatedAt = now;
    }

    if (biz && (inv.paidAmount || 0) > 0) {
      const revSign = isSale ? -1 : 1;
      if (inv.paymentMode === 'CASH') {
        biz.cashBalance = round2((biz.cashBalance || 0) + revSign * inv.paidAmount);
      } else if (bankAccount) {
        bankAccount.currentBalance = round2((bankAccount.currentBalance || 0) + revSign * inv.paidAmount);
        bankAccount.updatedAt = now;
        biz.totalBankBalance = round2((biz.totalBankBalance || 0) + revSign * inv.paidAmount);
      }
      biz.updatedAt = now;
    }

    if (party) {
      party.currentBalance = round2((party.currentBalance || 0) - (inv.remainingAmount || 0));
      party.totalVolume = round2(Math.max(0, (party.totalVolume || 0) - (inv.grandTotal || 0)));
      party.totalSettled = round2(Math.max(0, (party.totalSettled || 0) - (inv.paidAmount || 0)));
      party.updatedAt = now;
    }
  }

  delete v.invoices[bizId][invoiceId];
  for (const [tid, tx] of Object.entries(v.transactions[bizId])) {
    if (tx.referenceId === invoiceId) delete v.transactions[bizId][tid];
  }
  for (const [mid, mov] of Object.entries(v.stockMovements[bizId])) {
    if (mov.referenceId === invoiceId) delete v.stockMovements[bizId][mid];
  }
  await saveVault(v);
}

export async function recordPaymentOrReceipt(uid, bizId, {
  isReceiptFromCustomer,
  partyId,
  amount,
  paymentMode,
  bankAccountId,
  note = ''
}) {
  const amt = round2(Number(amount) || 0);
  if (amt <= 0) throw new Error('Amount must be greater than zero.');

  const v = await getVault();
  ensureBizMaps(v, bizId);
  const biz = v.businesses[bizId];
  const party = v.parties[bizId][partyId];
  if (!biz || !party) throw new Error('Business or party not found.');

  const useBank = paymentMode === 'BANK' && Boolean(bankAccountId);
  const bank = useBank ? v.bankAccounts[bizId][bankAccountId] || null : null;
  const now = Date.now();
  const sign = isReceiptFromCustomer ? 1 : -1;

  if (paymentMode === 'CASH') {
    biz.cashBalance = round2((biz.cashBalance || 0) + sign * amt);
  } else if (bank) {
    bank.currentBalance = round2((bank.currentBalance || 0) + sign * amt);
    bank.updatedAt = now;
    biz.totalBankBalance = round2((biz.totalBankBalance || 0) + sign * amt);
  }
  biz.updatedAt = now;

  party.currentBalance = round2((party.currentBalance || 0) - amt);
  party.totalSettled = round2((party.totalSettled || 0) + amt);
  party.updatedAt = now;

  const txId = randomId('tx', 12);
  v.transactions[bizId][txId] = {
    id: txId,
    userId: uid,
    businessId: bizId,
    txType: isReceiptFromCustomer ? 'RECEIPT' : 'PAYMENT',
    referenceId: party.id,
    partyId: party.id,
    partyName: party.name,
    bankAccountId: bank ? bank.id : '',
    category: isReceiptFromCustomer ? 'Customer Receipt' : 'Supplier Payment',
    amount: amt,
    paymentMode: bank ? 'BANK' : 'CASH',
    note: (note || '').trim().slice(0, 500),
    txDateEpoch: now,
    createdAt: now,
    updatedAt: now
  };

  await saveVault(v);
}

export async function recordExpense(uid, bizId, {
  category,
  amount,
  paymentMode,
  bankAccountId,
  note = ''
}) {
  const amt = round2(Number(amount) || 0);
  if (amt <= 0) throw new Error('Expense amount must be positive.');

  const v = await getVault();
  ensureBizMaps(v, bizId);
  const biz = v.businesses[bizId];
  if (!biz) throw new Error('Business not found.');

  const useBank = paymentMode === 'BANK' && Boolean(bankAccountId);
  const bank = useBank ? v.bankAccounts[bizId][bankAccountId] || null : null;
  const now = Date.now();

  if (useBank && bank) {
    bank.currentBalance = round2((bank.currentBalance || 0) - amt);
    bank.updatedAt = now;
    biz.totalBankBalance = round2((biz.totalBankBalance || 0) - amt);
  } else {
    biz.cashBalance = round2((biz.cashBalance || 0) - amt);
  }
  biz.updatedAt = now;

  const safeCat = ((category || '').trim() || 'General').slice(0, 80);
  const safeMode = useBank && bank ? 'BANK' : 'CASH';
  const expId = randomId('exp', 12);
  v.expenses[bizId][expId] = {
    id: expId,
    userId: uid,
    businessId: bizId,
    category: safeCat,
    amount: amt,
    paymentMode: safeMode,
    bankAccountId: bank ? bank.id : '',
    note: (note || '').trim().slice(0, 500),
    expenseDateEpoch: now,
    createdAt: now,
    updatedAt: now
  };

  const txId = randomId('tx', 12);
  v.transactions[bizId][txId] = {
    id: txId,
    userId: uid,
    businessId: bizId,
    txType: 'EXPENSE',
    referenceId: expId,
    partyId: '',
    partyName: safeCat,
    bankAccountId: bank ? bank.id : '',
    category: safeCat,
    amount: amt,
    paymentMode: safeMode,
    note: (note || '').trim().slice(0, 500),
    txDateEpoch: now,
    createdAt: now,
    updatedAt: now
  };

  await saveVault(v);
}

export async function recordCashBankTransfer(uid, bizId, { txType, amount, bankAccountId, note = '' }) {
  const amt = round2(Number(amount) || 0);
  if (amt <= 0) throw new Error('Amount must be greater than zero.');

  const v = await getVault();
  ensureBizMaps(v, bizId);
  const biz = v.businesses[bizId];
  if (!biz) throw new Error('Business not found.');
  const bank = bankAccountId ? v.bankAccounts[bizId][bankAccountId] || null : null;
  const now = Date.now();

  let nextCash = biz.cashBalance || 0;
  let nextTotalBank = biz.totalBankBalance || 0;
  let nextBankBal = bank ? bank.currentBalance || 0 : 0;
  let mode = 'CASH';

  if (txType === 'CASH_IN') {
    nextCash = round2(nextCash + amt);
  } else if (txType === 'CASH_OUT') {
    nextCash = round2(nextCash - amt);
  } else if (txType === 'BANK_DEPOSIT') {
    if (!bank) throw new Error('Select a bank account.');
    nextCash = round2(nextCash - amt);
    nextBankBal = round2(nextBankBal + amt);
    nextTotalBank = round2(nextTotalBank + amt);
    mode = 'BANK';
  } else if (txType === 'BANK_WITHDRAWAL') {
    if (!bank) throw new Error('Select a bank account.');
    nextCash = round2(nextCash + amt);
    nextBankBal = round2(nextBankBal - amt);
    nextTotalBank = round2(nextTotalBank - amt);
    mode = 'BANK';
  } else {
    throw new Error('Unsupported transfer type.');
  }

  biz.cashBalance = nextCash;
  biz.totalBankBalance = nextTotalBank;
  biz.updatedAt = now;
  if (bank) {
    bank.currentBalance = nextBankBal;
    bank.updatedAt = now;
  }

  const txId = randomId('tx', 12);
  v.transactions[bizId][txId] = {
    id: txId,
    userId: uid,
    businessId: bizId,
    txType,
    referenceId: bank ? bank.id : '',
    partyId: '',
    partyName: bank ? bank.bankName : 'Cash Register',
    bankAccountId: bank ? bank.id : '',
    category: txType.replace(/_/g, ' '),
    amount: amt,
    paymentMode: mode,
    note: (note || '').trim().slice(0, 500),
    txDateEpoch: now,
    createdAt: now,
    updatedAt: now
  };

  await saveVault(v);
}

export async function addBankAccount(uid, bizId, { bankName, accountLast4 = '', ifsc = '', openingBalance = 0 }) {
  const v = await getVault();
  ensureBizMaps(v, bizId);
  const biz = v.businesses[bizId];
  if (!biz) throw new Error('Business not found.');
  const accId = randomId('bank', 10);
  const safeBal = round2(Number(openingBalance) || 0);
  const now = Date.now();

  v.bankAccounts[bizId][accId] = {
    id: accId,
    userId: uid,
    businessId: bizId,
    bankName: (bankName || '').trim().slice(0, 100),
    accountLast4: (accountLast4 || '').trim().slice(0, 10),
    ifsc: (ifsc || '').trim().toUpperCase().slice(0, 20),
    openingBalance: safeBal,
    currentBalance: safeBal,
    isDefault: false,
    createdAt: now,
    updatedAt: now
  };
  biz.totalBankBalance = round2((biz.totalBankBalance || 0) + safeBal);
  biz.updatedAt = now;
  await saveVault(v);
}

export async function restoreBusinessFromBackupJson(uid, jsonText) {
  let root;
  try {
    root = JSON.parse(String(jsonText || ''));
  } catch (_) {
    throw new Error('Invalid backup JSON file.');
  }
  if (!root || typeof root !== 'object' || !root.business) {
    throw new Error('This file is not a valid MD Business Manager backup.');
  }
  const bizJson = root.business || {};
  const bankList = Array.isArray(root.bankAccounts) ? root.bankAccounts : [];
  const primaryBank = bankList[0] || {};
  const bizId = await createBusiness(uid, {
    name: `${(bizJson.name || 'Restored Business').trim()} (Restored)`,
    businessType: bizJson.businessType || 'Retail & Wholesale',
    gstin: bizJson.gstin || '',
    phone: bizJson.phone || '',
    address: bizJson.address || '',
    openingCash: Number(bizJson.cashBalance) || 0,
    openingBankName: primaryBank.bankName || 'Primary Bank Account',
    openingBankBalance: Number(primaryBank.currentBalance) || 0
  });

  for (let i = 1; i < bankList.length; i += 1) {
    const b = bankList[i] || {};
    await addBankAccount(uid, bizId, {
      bankName: b.bankName || `Bank ${i + 1}`,
      accountLast4: b.accountLast4 || '',
      ifsc: b.ifsc || '',
      openingBalance: Number(b.currentBalance) || 0
    });
  }

  const partiesList = Array.isArray(root.parties) ? root.parties : [];
  for (const p of partiesList) {
    const pId = await saveParty(uid, bizId, {
      partyType: p.partyType === 'SUPPLIER' ? 'SUPPLIER' : 'CUSTOMER',
      partyCode: p.partyCode || '',
      name: p.name || 'Party',
      contactPerson: p.contactPerson || '',
      businessName: p.businessName || '',
      mobile: p.mobile || '',
      whatsapp: p.whatsapp || '',
      address: p.address || '',
      gstin: p.gstin || '',
      openingBalance: Number(p.currentBalance ?? p.openingBalance) || 0,
      notes: p.notes || ''
    });
    if (p.currentBalance !== undefined && p.openingBalance !== undefined) {
      const v = await getVault();
      if (v.parties[bizId]?.[pId]) {
        v.parties[bizId][pId].openingBalance = round2(Number(p.openingBalance) || 0);
        v.parties[bizId][pId].currentBalance = round2(Number(p.currentBalance) || 0);
        await saveVault(v);
      }
    }
  }

  const prodList = Array.isArray(root.products) ? root.products : [];
  for (const pr of prodList) {
    const curStk = Number(pr.currentStock ?? pr.openingStock) || 0;
    const prodId = await saveProduct(uid, bizId, {
      code: pr.code || '',
      name: pr.name || 'Product',
      category: pr.category || 'General',
      unit: pr.unit || 'Pcs',
      purchasePrice: Number(pr.purchasePrice) || 0,
      salePrice: Number(pr.salePrice) || 0,
      gstPercent: Number(pr.gstPercent) || 0,
      openingStock: curStk,
      lowStockThreshold: Number(pr.lowStockThreshold) || 0
    });
    if (pr.avgCostPrice !== undefined) {
      const v = await getVault();
      if (v.products[bizId]?.[prodId]) {
        const avg = round2(Number(pr.avgCostPrice) || 0);
        v.products[bizId][prodId].avgCostPrice = avg;
        v.products[bizId][prodId].stockValue = round2(curStk * avg);
        await saveVault(v);
      }
    }
  }
  return bizId;
}
