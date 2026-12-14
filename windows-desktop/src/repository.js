import {
  collection,
  doc,
  getDoc,
  getDocs,
  limit,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  deleteDoc
} from 'firebase/firestore';
import { db } from './firebase.js';
import {
  computeLineItem,
  computeNewWeightedAverageCost,
  round2
} from './accounting.js';

function randomId(prefix, len = 12) {
  const chars = 'abcdefghijklmnopqrstuvwxyz0123456789';
  let out = '';
  for (let i = 0; i < len; i++) {
    out += chars[Math.floor(Math.random() * chars.length)];
  }
  return `${prefix}_${out}`;
}

function userDoc(uid) {
  return doc(db, 'users', uid);
}
function businessesCol(uid) {
  return collection(db, 'users', uid, 'businesses');
}
function businessDoc(uid, bizId) {
  return doc(db, 'users', uid, 'businesses', bizId);
}
function bankAccountsCol(uid, bizId) {
  return collection(db, 'users', uid, 'businesses', bizId, 'bankAccounts');
}
function partiesCol(uid, bizId) {
  return collection(db, 'users', uid, 'businesses', bizId, 'parties');
}
function productsCol(uid, bizId) {
  return collection(db, 'users', uid, 'businesses', bizId, 'products');
}
function invoicesCol(uid, bizId) {
  return collection(db, 'users', uid, 'businesses', bizId, 'invoices');
}
function transactionsCol(uid, bizId) {
  return collection(db, 'users', uid, 'businesses', bizId, 'transactions');
}
function stockMovementsCol(uid, bizId) {
  return collection(db, 'users', uid, 'businesses', bizId, 'stockMovements');
}
function expensesCol(uid, bizId) {
  return collection(db, 'users', uid, 'businesses', bizId, 'expenses');
}

function mapSnapDocs(snap) {
  return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
}

export function observeUserProfile(uid, onData, onError) {
  return onSnapshot(
    userDoc(uid),
    (snap) => onData(snap.exists() ? { id: snap.id, ...snap.data() } : null),
    onError
  );
}

export function observeBusinesses(uid, onData, onError) {
  return onSnapshot(businessesCol(uid), (snap) => onData(mapSnapDocs(snap)), onError);
}

export function observeBankAccounts(uid, bizId, onData, onError) {
  return onSnapshot(bankAccountsCol(uid, bizId), (snap) => onData(mapSnapDocs(snap)), onError);
}

export function observeParties(uid, bizId, onData, onError) {
  return onSnapshot(
    partiesCol(uid, bizId),
    (snap) => {
      const list = mapSnapDocs(snap).sort((a, b) =>
        (a.name || '').toLowerCase().localeCompare((b.name || '').toLowerCase())
      );
      onData(list);
    },
    onError
  );
}

export function observeProducts(uid, bizId, onData, onError) {
  return onSnapshot(
    productsCol(uid, bizId),
    (snap) => {
      const list = mapSnapDocs(snap).sort((a, b) =>
        (a.name || '').toLowerCase().localeCompare((b.name || '').toLowerCase())
      );
      onData(list);
    },
    onError
  );
}

export function observeInvoices(uid, bizId, onData, onError) {
  const q = query(invoicesCol(uid, bizId), orderBy('invoiceDateEpoch', 'desc'));
  return onSnapshot(q, (snap) => onData(mapSnapDocs(snap)), onError);
}

export function observeTransactions(uid, bizId, onData, onError) {
  const q = query(transactionsCol(uid, bizId), orderBy('txDateEpoch', 'desc'));
  return onSnapshot(q, (snap) => onData(mapSnapDocs(snap)), onError);
}

export function observeStockMovements(uid, bizId, onData, onError) {
  const q = query(stockMovementsCol(uid, bizId), orderBy('movementDateEpoch', 'desc'));
  return onSnapshot(q, (snap) => onData(mapSnapDocs(snap)), onError);
}

export function observeExpenses(uid, bizId, onData, onError) {
  const q = query(expensesCol(uid, bizId), orderBy('expenseDateEpoch', 'desc'));
  return onSnapshot(q, (snap) => onData(mapSnapDocs(snap)), onError);
}

export async function ensureUserProfile(uid, displayName, email) {
  const ref = userDoc(uid);
  const snap = await getDoc(ref);
  if (snap.exists()) return { id: snap.id, ...snap.data() };

  const safeName = (displayName || '').trim().slice(0, 100) || 'Business Owner';
  await setDoc(ref, {
    userId: uid,
    displayName: safeName,
    email: (email || '').trim().slice(0, 160),
    activeBusinessId: '',
    preferredLanguage: 'en',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  const created = await getDoc(ref);
  return created.exists() ? { id: created.id, ...created.data() } : { id: uid, userId: uid, displayName: safeName, email, preferredLanguage: 'en' };
}

export async function updateLanguagePreference(uid, languageCode) {
  const lang = languageCode === 'hi' ? 'hi' : 'en';
  await updateDoc(userDoc(uid), {
    preferredLanguage: lang,
    updatedAt: serverTimestamp()
  });
}

export async function switchActiveBusiness(uid, businessId) {
  await updateDoc(userDoc(uid), {
    activeBusinessId: businessId,
    updatedAt: serverTimestamp()
  });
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
  const bizId = randomId('biz', 12);
  const bizRef = businessDoc(uid, bizId);
  const bankId = randomId('bank', 10);
  const bankRef = doc(bankAccountsCol(uid, bizId), bankId);
  const profRef = userDoc(uid);

  const safeBankName = (openingBankName || '').trim().slice(0, 100) || 'Primary Bank Account';
  const safeCash = round2(Math.max(0, Number(openingCash) || 0));
  const safeBank = round2(Math.max(0, Number(openingBankBalance) || 0));

  await runTransaction(db, async (tx) => {
    const profSnap = await tx.get(profRef);
    tx.set(bizRef, {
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
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    tx.set(bankRef, {
      userId: uid,
      businessId: bizId,
      bankName: safeBankName,
      accountLast4: '',
      ifsc: '',
      openingBalance: safeBank,
      currentBalance: safeBank,
      isDefault: true,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    if (profSnap.exists()) {
      tx.update(profRef, {
        activeBusinessId: bizId,
        updatedAt: serverTimestamp()
      });
    }
  });
  return bizId;
}

export async function updateBusinessProfile(uid, biz) {
  await updateDoc(businessDoc(uid, biz.id), {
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
    updatedAt: serverTimestamp()
  });
}

export async function updateInvoiceSettings(uid, biz) {
  const paper = biz.defaultPaperFormat === 'THERMAL_80MM' ? 'THERMAL_80MM' : 'A4';
  const discType = biz.discountType === 'BEFORE_TAX' ? 'BEFORE_TAX' : 'AFTER_TAX';
  const currency = ['INR', 'USD', 'EUR', 'AED'].includes(biz.invoiceCurrency) ? biz.invoiceCurrency : 'INR';

  await updateDoc(businessDoc(uid, biz.id), {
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
    updatedAt: serverTimestamp()
  });
}

export async function saveParty(uid, bizId, party) {
  const isCreate = !party.id;
  const partyId = isCreate ? randomId('pty', 12) : party.id;
  const ref = doc(partiesCol(uid, bizId), partyId);
  const prefix = party.partyType === 'SUPPLIER' ? 'SUP' : 'CUS';
  const partyCode = (party.partyCode || '').trim() || `${prefix}-${Math.floor(1000 + Math.random() * 9000)}`;

  if (isCreate) {
    const openBal = round2(Number(party.openingBalance) || 0);
    await setDoc(ref, {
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
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    await updateDoc(ref, {
      name: (party.name || '').trim().slice(0, 120),
      contactPerson: (party.contactPerson || '').trim().slice(0, 120),
      businessName: (party.businessName || '').trim().slice(0, 120),
      mobile: (party.mobile || '').trim().slice(0, 32),
      whatsapp: (party.whatsapp || '').trim().slice(0, 32),
      address: (party.address || '').trim().slice(0, 300),
      gstin: (party.gstin || '').trim().toUpperCase().slice(0, 32),
      notes: (party.notes || '').trim().slice(0, 500),
      updatedAt: serverTimestamp()
    });
  }
  return partyId;
}

export async function deletePartyWithSafeguard(uid, bizId, party) {
  const linkedInv = await getDocs(query(invoicesCol(uid, bizId), where('partyId', '==', party.id), limit(1)));
  const linkedTx = await getDocs(query(transactionsCol(uid, bizId), where('partyId', '==', party.id), limit(1)));
  if (!linkedInv.empty || !linkedTx.empty) {
    throw new Error(`Cannot delete ${party.name} because linked invoices or transactions exist.`);
  }
  await deleteDoc(doc(partiesCol(uid, bizId), party.id));
}

export async function saveProduct(uid, bizId, product) {
  const isCreate = !product.id;
  const prodId = isCreate ? randomId('prd', 12) : product.id;
  const ref = doc(productsCol(uid, bizId), prodId);
  const safeCode = ((product.code || '').trim() || `SKU-${Math.floor(1000 + Math.random() * 9000)}`).slice(0, 60);
  const safeOpen = Math.max(0, Number(product.openingStock) || 0);
  const safePurchase = round2(Math.max(0, Number(product.purchasePrice) || 0));
  const safeSale = round2(Math.max(0, Number(product.salePrice) || 0));
  const safeGst = Math.min(100, Math.max(0, Number(product.gstPercent) || 0));
  const safeThreshold = Math.max(0, Number(product.lowStockThreshold) || 0);

  if (isCreate) {
    const movRef = doc(stockMovementsCol(uid, bizId), randomId('mov', 12));
    const stockVal = round2(safeOpen * safePurchase);
    await runTransaction(db, async (tx) => {
      tx.set(ref, {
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
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
      if (safeOpen > 0) {
        tx.set(movRef, {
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
          movementDateEpoch: Math.floor(Date.now()),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        });
      }
    });
  } else {
    await updateDoc(ref, {
      code: safeCode,
      name: (product.name || '').trim().slice(0, 140),
      category: ((product.category || '').trim() || 'General').slice(0, 80),
      unit: ((product.unit || '').trim() || 'Pcs').slice(0, 30),
      purchasePrice: safePurchase,
      salePrice: safeSale,
      gstPercent: safeGst,
      lowStockThreshold: safeThreshold,
      updatedAt: serverTimestamp()
    });
  }
  return prodId;
}

export async function adjustStock(uid, bizId, productId, deltaQty, note) {
  const prodRef = doc(productsCol(uid, bizId), productId);
  const movRef = doc(stockMovementsCol(uid, bizId), randomId('mov', 12));

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(prodRef);
    if (!snap.exists()) throw new Error('Product not found');
    const prod = snap.data();
    const nextStock = round2((prod.currentStock || 0) + Number(deltaQty));
    if (nextStock < 0) {
      throw new Error(`Insufficient stock for ${prod.name}. Available: ${prod.currentStock}`);
    }
    const nextVal = round2(nextStock * (prod.avgCostPrice || 0));
    tx.update(prodRef, {
      currentStock: nextStock,
      stockValue: nextVal,
      updatedAt: serverTimestamp()
    });
    tx.set(movRef, {
      userId: uid,
      businessId: bizId,
      productId: snap.id,
      productName: prod.name,
      movementType: 'ADJUSTMENT',
      quantityDelta: round2(Number(deltaQty)),
      unitCost: prod.avgCostPrice || 0,
      balanceAfter: nextStock,
      referenceId: productId,
      note: ((note || '').trim() || 'Manual stock adjustment').slice(0, 300),
      movementDateEpoch: Math.floor(Date.now()),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  });
}

export async function deleteProduct(uid, bizId, productId) {
  if (!productId) throw new Error('Product ID is required.');
  const movSnaps = await getDocs(
    query(stockMovementsCol(uid, bizId), where('productId', '==', productId))
  );
  const refsToDelete = [
    ...movSnaps.docs.map((d) => d.ref),
    doc(productsCol(uid, bizId), productId)
  ];
  for (let i = 0; i < refsToDelete.length; i += 450) {
    const batch = writeBatch(db);
    refsToDelete.slice(i, i + 450).forEach((r) => batch.delete(r));
    await batch.commit();
  }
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

  const dup = await getDocs(
    query(
      invoicesCol(uid, bizId),
      where('invoiceNumber', '==', cleanNumber),
      where('invoiceType', '==', invoiceType),
      where('status', '==', 'ACTIVE'),
      limit(1)
    )
  );
  if (!dup.empty) {
    throw new Error(`Duplicate invoice number: ${cleanNumber}`);
  }

  const invId = randomId('inv', 12);
  const invRef = doc(invoicesCol(uid, bizId), invId);
  const bizRef = businessDoc(uid, bizId);
  const partyRef = doc(partiesCol(uid, bizId), partyId);
  const useBank = paymentMode === 'BANK' && bankAccountId && Number(paidAmount) > 0;
  const bankRef = useBank ? doc(bankAccountsCol(uid, bizId), bankAccountId) : null;
  const safeEpoch = Math.floor(Number(invoiceDateEpoch) || Date.now());

  await runTransaction(db, async (tx) => {
    const bizSnap = await tx.get(bizRef);
    if (!bizSnap.exists()) throw new Error('Business not found');
    const biz = bizSnap.data();

    const partySnap = await tx.get(partyRef);
    if (!partySnap.exists()) throw new Error('Selected party not found');
    const party = { id: partySnap.id, ...partySnap.data() };

    const expectedType = invoiceType === 'SALE' ? 'CUSTOMER' : 'SUPPLIER';
    if (party.partyType !== expectedType) {
      throw new Error(`Party type mismatch: expected ${expectedType}`);
    }

    let bankAccount = null;
    if (bankRef) {
      const bankSnap = await tx.get(bankRef);
      if (bankSnap.exists()) bankAccount = { id: bankSnap.id, ...bankSnap.data() };
    }

    const distinctProductIds = [...new Set(items.map((i) => i.productId))];
    const productMap = {};
    for (const pid of distinctProductIds) {
      const pSnap = await tx.get(doc(productsCol(uid, bizId), pid));
      if (!pSnap.exists()) throw new Error(`Product ${pid} not found`);
      productMap[pid] = { id: pSnap.id, ...pSnap.data() };
    }

    let totalCogs = 0;
    const finalizedItems = [];
    const stockMovementWrites = [];

    for (const pid of distinctProductIds) {
      const prod = productMap[pid];
      const lineGroup = items.filter((i) => i.productId === pid);
      const totalQty = lineGroup.reduce((s, i) => s + (Number(i.quantity) || 0), 0);

      if (invoiceType === 'SALE') {
        if ((prod.currentStock || 0) < totalQty) {
          throw new Error(`Insufficient stock for ${prod.name}: available ${prod.currentStock}, requested ${totalQty}`);
        }
        const nextStock = round2((prod.currentStock || 0) - totalQty);
        const nextVal = round2(nextStock * (prod.avgCostPrice || 0));

        tx.update(doc(productsCol(uid, bizId), pid), {
          currentStock: nextStock,
          stockValue: nextVal,
          updatedAt: serverTimestamp()
        });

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

        stockMovementWrites.push([
          randomId('mov', 12),
          {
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
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp()
          }
        ]);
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

        tx.update(doc(productsCol(uid, bizId), pid), {
          purchasePrice: latestPurchaseRate,
          avgCostPrice: runningAvg,
          currentStock: runningQty,
          stockValue: round2(runningQty * runningAvg),
          updatedAt: serverTimestamp()
        });

        stockMovementWrites.push([
          randomId('mov', 12),
          {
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
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp()
          }
        ]);
      }
    }

    const subtotal = round2(finalizedItems.reduce((s, i) => s + i.quantity * i.rate, 0));
    const totalDiscount = round2(finalizedItems.reduce((s, i) => s + i.discountAmount, 0));
    const totalGst = round2(finalizedItems.reduce((s, i) => s + i.gstAmount, 0));
    const grandTotal = round2(finalizedItems.reduce((s, i) => s + i.lineTotal, 0));
    const effectivePaid = paymentMode === 'CREDIT' ? 0 : Math.min(grandTotal, Math.max(0, Number(paidAmount) || 0));
    const remaining = round2(Math.max(0, grandTotal - effectivePaid));
    const effectiveMode = effectivePaid <= 0 ? 'CREDIT' : paymentMode;

    let nextCash = biz.cashBalance || 0;
    let nextTotalBank = biz.totalBankBalance || 0;
    if (effectivePaid > 0) {
      const sign = invoiceType === 'SALE' ? 1 : -1;
      if (effectiveMode === 'CASH') {
        nextCash = round2(nextCash + sign * effectivePaid);
      } else if (effectiveMode === 'BANK' && bankRef && bankAccount) {
        nextTotalBank = round2(nextTotalBank + sign * effectivePaid);
        tx.update(bankRef, {
          currentBalance: round2((bankAccount.currentBalance || 0) + sign * effectivePaid),
          updatedAt: serverTimestamp()
        });
      }
    }

    const nextSaleCounter = invoiceType === 'SALE' ? Math.floor((biz.saleInvoiceCounter || 1) + 1) : Math.floor(biz.saleInvoiceCounter || 1);
    const nextPurchaseCounter = invoiceType === 'PURCHASE' ? Math.floor((biz.purchaseInvoiceCounter || 1) + 1) : Math.floor(biz.purchaseInvoiceCounter || 1);

    tx.update(bizRef, {
      cashBalance: nextCash,
      totalBankBalance: nextTotalBank,
      saleInvoiceCounter: nextSaleCounter,
      purchaseInvoiceCounter: nextPurchaseCounter,
      updatedAt: serverTimestamp()
    });

    tx.update(partyRef, {
      currentBalance: round2((party.currentBalance || 0) + remaining),
      totalVolume: round2((party.totalVolume || 0) + grandTotal),
      totalSettled: round2((party.totalSettled || 0) + effectivePaid),
      updatedAt: serverTimestamp()
    });

    tx.set(invRef, {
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
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    for (const [movId, payload] of stockMovementWrites) {
      tx.set(doc(stockMovementsCol(uid, bizId), movId), payload);
    }

    tx.set(doc(transactionsCol(uid, bizId), randomId('tx', 12)), {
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
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  });

  return invId;
}

export async function cancelInvoiceAtomic(uid, bizId, invoiceId, reason = 'Cancelled on Desktop') {
  const invRef = doc(invoicesCol(uid, bizId), invoiceId);
  const bizRef = businessDoc(uid, bizId);

  await runTransaction(db, async (tx) => {
    const invSnap = await tx.get(invRef);
    if (!invSnap.exists()) throw new Error('Invoice not found');
    const inv = { id: invSnap.id, ...invSnap.data() };
    if (inv.status !== 'ACTIVE') throw new Error('Invoice is already cancelled.');

    const biz = (await tx.get(bizRef)).data();
    const partyRef = doc(partiesCol(uid, bizId), inv.partyId);
    const partySnap = await tx.get(partyRef);
    const party = partySnap.exists() ? partySnap.data() : null;

    const useBank = inv.paymentMode === 'BANK' && inv.bankAccountId && (inv.paidAmount || 0) > 0;
    const bankRef = useBank ? doc(bankAccountsCol(uid, bizId), inv.bankAccountId) : null;
    const bankSnap = bankRef ? await tx.get(bankRef) : null;
    const bankAccount = bankSnap && bankSnap.exists() ? bankSnap.data() : null;

    const distinctPids = [...new Set((inv.items || []).map((i) => i.productId))];
    const prodMap = {};
    for (const pid of distinctPids) {
      const pSnap = await tx.get(doc(productsCol(uid, bizId), pid));
      if (pSnap.exists()) prodMap[pid] = { id: pSnap.id, ...pSnap.data() };
    }

    const now = Math.floor(Date.now());
    const isSale = inv.invoiceType === 'SALE';

    for (const pid of distinctPids) {
      const prod = prodMap[pid];
      if (!prod) continue;
      const qty = inv.items.filter((i) => i.productId === pid).reduce((s, i) => s + (i.quantity || 0), 0);
      const delta = isSale ? qty : -qty;
      const nextStock = round2((prod.currentStock || 0) + delta);
      if (nextStock < 0) throw new Error(`Insufficient stock for reversal of ${prod.name}`);

      tx.update(doc(productsCol(uid, bizId), pid), {
        currentStock: nextStock,
        stockValue: round2(nextStock * (prod.avgCostPrice || 0)),
        updatedAt: serverTimestamp()
      });
      tx.set(doc(stockMovementsCol(uid, bizId), randomId('mov', 12)), {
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
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
    }

    if ((inv.paidAmount || 0) > 0) {
      const revSign = isSale ? -1 : 1;
      let nextCash = biz.cashBalance || 0;
      let nextBankTotal = biz.totalBankBalance || 0;
      if (inv.paymentMode === 'CASH') {
        nextCash = round2(nextCash + revSign * inv.paidAmount);
      } else if (bankRef && bankAccount) {
        nextBankTotal = round2(nextBankTotal + revSign * inv.paidAmount);
        tx.update(bankRef, {
          currentBalance: round2((bankAccount.currentBalance || 0) + revSign * inv.paidAmount),
          updatedAt: serverTimestamp()
        });
      }
      tx.update(bizRef, {
        cashBalance: nextCash,
        totalBankBalance: nextBankTotal,
        updatedAt: serverTimestamp()
      });
    }

    if (party) {
      tx.update(partyRef, {
        currentBalance: round2((party.currentBalance || 0) - (inv.remainingAmount || 0)),
        totalVolume: round2(Math.max(0, (party.totalVolume || 0) - (inv.grandTotal || 0))),
        totalSettled: round2(Math.max(0, (party.totalSettled || 0) - (inv.paidAmount || 0))),
        updatedAt: serverTimestamp()
      });
    }

    tx.update(invRef, {
      status: 'CANCELLED',
      notes: (reason || 'Cancelled with reversal').slice(0, 500),
      updatedAt: serverTimestamp()
    });

    tx.set(doc(transactionsCol(uid, bizId), randomId('tx', 12)), {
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
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  });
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

  const invRef = doc(invoicesCol(uid, bizId), invoiceId);
  const bizRef = businessDoc(uid, bizId);
  const preSnap = await getDoc(invRef);
  if (!preSnap.exists()) throw new Error('Invoice not found');
  const preInv = preSnap.data();
  if (preInv.status !== 'ACTIVE') throw new Error('Cancelled invoices cannot be edited.');

  const dup = await getDocs(
    query(
      invoicesCol(uid, bizId),
      where('invoiceNumber', '==', cleanNumber),
      where('invoiceType', '==', preInv.invoiceType),
      where('status', '==', 'ACTIVE')
    )
  );
  if (dup.docs.some((d) => d.id !== invoiceId)) {
    throw new Error(`Duplicate invoice number: ${cleanNumber}`);
  }

  const oldTxSnaps = await getDocs(
    query(transactionsCol(uid, bizId), where('referenceId', '==', invoiceId))
  );
  const safeEpoch = Math.floor(Number(invoiceDateEpoch) || Date.now());

  await runTransaction(db, async (tx) => {
    // --- READ PHASE (all reads before writes) ---
    const invSnap = await tx.get(invRef);
    if (!invSnap.exists()) throw new Error('Invoice not found');
    const inv = { id: invSnap.id, ...invSnap.data() };
    if (inv.status !== 'ACTIVE') throw new Error('Cancelled invoices cannot be edited.');
    const isSale = inv.invoiceType === 'SALE';

    const bizSnap = await tx.get(bizRef);
    if (!bizSnap.exists()) throw new Error('Business not found');
    const biz = bizSnap.data();

    const oldPartyRef = doc(partiesCol(uid, bizId), inv.partyId);
    const newPartyRef = doc(partiesCol(uid, bizId), partyId);
    const oldPartySnap = await tx.get(oldPartyRef);
    const oldParty = oldPartySnap.exists() ? { id: oldPartySnap.id, ...oldPartySnap.data() } : null;
    let newParty;
    if (partyId === inv.partyId) {
      if (!oldParty) throw new Error('Party not found');
      newParty = oldParty;
    } else {
      const newPartySnap = await tx.get(newPartyRef);
      if (!newPartySnap.exists()) throw new Error('Selected party not found');
      newParty = { id: newPartySnap.id, ...newPartySnap.data() };
    }

    const expectedType = isSale ? 'CUSTOMER' : 'SUPPLIER';
    if (newParty.partyType !== expectedType) {
      throw new Error(`Party type mismatch: expected ${expectedType}`);
    }

    const oldBankId = (inv.paymentMode === 'BANK' && inv.bankAccountId && (inv.paidAmount || 0) > 0)
      ? inv.bankAccountId : '';
    const newBankId = (paymentMode === 'BANK' && bankAccountId && Number(paidAmount) > 0)
      ? bankAccountId : '';
    const bankIds = [...new Set([oldBankId, newBankId].filter(Boolean))];
    const bankMap = {};
    for (const bid of bankIds) {
      const bSnap = await tx.get(doc(bankAccountsCol(uid, bizId), bid));
      bankMap[bid] = bSnap.exists() ? { id: bSnap.id, ...bSnap.data() } : null;
    }

    const allPids = [...new Set([
      ...(inv.items || []).map((i) => i.productId),
      ...items.map((i) => i.productId)
    ].filter(Boolean))];
    const prodMap = {};
    for (const pid of allPids) {
      const pSnap = await tx.get(doc(productsCol(uid, bizId), pid));
      prodMap[pid] = pSnap.exists() ? { id: pSnap.id, ...pSnap.data() } : null;
    }

    // --- COMPUTE PHASE ---
    let totalCogs = 0;
    const finalizedItems = [];
    const stockMovementWrites = [];
    const prodUpdates = [];

    for (const pid of allPids) {
      const prod = prodMap[pid];
      const newLinesForPid = items.filter((i) => i.productId === pid);
      if (!prod) {
        if (newLinesForPid.length > 0) throw new Error(`Product ${pid} not found`);
        continue;
      }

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
        const oldNetCostTotal = oldLinesForPid.reduce((s, i) => {
          return s + Math.max(0, (Number(i.quantity) || 0) * (Number(i.rate) || 0) - (Number(i.discountAmount) || 0));
        }, 0);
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

      prodUpdates.push([
        pid,
        {
          purchasePrice: finalPurchasePrice,
          avgCostPrice: finalAvgCost,
          currentStock: finalStock,
          stockValue: round2(finalStock * finalAvgCost),
          updatedAt: serverTimestamp()
        }
      ]);

      const netDelta = round2(finalStock - (prod.currentStock || 0));
      if (Math.abs(netDelta) > 0.0001) {
        stockMovementWrites.push([
          randomId('mov', 12),
          {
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
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp()
          }
        ]);
      }
    }

    const subtotal = round2(finalizedItems.reduce((s, i) => s + i.quantity * i.rate, 0));
    const totalDiscount = round2(finalizedItems.reduce((s, i) => s + i.discountAmount, 0));
    const totalGst = round2(finalizedItems.reduce((s, i) => s + i.gstAmount, 0));
    const grandTotal = round2(finalizedItems.reduce((s, i) => s + i.lineTotal, 0));
    const effectivePaid = paymentMode === 'CREDIT' ? 0 : Math.min(grandTotal, Math.max(0, Number(paidAmount) || 0));
    const remaining = round2(Math.max(0, grandTotal - effectivePaid));
    const effectiveMode = effectivePaid <= 0 ? 'CREDIT' : paymentMode;

    let nextCash = biz.cashBalance || 0;
    let nextTotalBank = biz.totalBankBalance || 0;
    const bankBalances = {};
    for (const bid of bankIds) {
      bankBalances[bid] = bankMap[bid]?.currentBalance || 0;
    }

    if ((inv.paidAmount || 0) > 0) {
      const revSign = isSale ? -1 : 1;
      if (inv.paymentMode === 'CASH') {
        nextCash = round2(nextCash + revSign * inv.paidAmount);
      } else if (oldBankId && bankMap[oldBankId]) {
        bankBalances[oldBankId] = round2((bankBalances[oldBankId] || 0) + revSign * inv.paidAmount);
        nextTotalBank = round2(nextTotalBank + revSign * inv.paidAmount);
      }
    }

    const resolvedBankId = (effectiveMode === 'BANK' && newBankId && bankMap[newBankId]) ? newBankId : '';
    if (effectivePaid > 0) {
      const newSign = isSale ? 1 : -1;
      if (effectiveMode === 'CASH') {
        nextCash = round2(nextCash + newSign * effectivePaid);
      } else if (resolvedBankId) {
        bankBalances[resolvedBankId] = round2((bankBalances[resolvedBankId] || 0) + newSign * effectivePaid);
        nextTotalBank = round2(nextTotalBank + newSign * effectivePaid);
      }
    }

    const partyBals = {};
    if (oldParty) {
      partyBals[oldParty.id] = {
        curr: oldParty.currentBalance || 0,
        vol: oldParty.totalVolume || 0,
        set: oldParty.totalSettled || 0
      };
    }
    if (!partyBals[newParty.id]) {
      partyBals[newParty.id] = {
        curr: newParty.currentBalance || 0,
        vol: newParty.totalVolume || 0,
        set: newParty.totalSettled || 0
      };
    }
    if (partyBals[inv.partyId]) {
      partyBals[inv.partyId].curr = round2(partyBals[inv.partyId].curr - (inv.remainingAmount || 0));
      partyBals[inv.partyId].vol = round2(Math.max(0, partyBals[inv.partyId].vol - (inv.grandTotal || 0)));
      partyBals[inv.partyId].set = round2(Math.max(0, partyBals[inv.partyId].set - (inv.paidAmount || 0)));
    }
    partyBals[newParty.id].curr = round2(partyBals[newParty.id].curr + remaining);
    partyBals[newParty.id].vol = round2(partyBals[newParty.id].vol + grandTotal);
    partyBals[newParty.id].set = round2(partyBals[newParty.id].set + effectivePaid);

    // --- WRITE PHASE ---
    for (const [pid, pUpdate] of prodUpdates) {
      tx.update(doc(productsCol(uid, bizId), pid), pUpdate);
    }
    for (const [bid, bal] of Object.entries(bankBalances)) {
      if (bankMap[bid]) {
        tx.update(doc(bankAccountsCol(uid, bizId), bid), {
          currentBalance: bal,
          updatedAt: serverTimestamp()
        });
      }
    }
    tx.update(bizRef, {
      cashBalance: nextCash,
      totalBankBalance: nextTotalBank,
      updatedAt: serverTimestamp()
    });
    for (const [pidKey, pBal] of Object.entries(partyBals)) {
      tx.update(doc(partiesCol(uid, bizId), pidKey), {
        currentBalance: pBal.curr,
        totalVolume: pBal.vol,
        totalSettled: pBal.set,
        updatedAt: serverTimestamp()
      });
    }

    tx.update(invRef, {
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
      bankAccountId: resolvedBankId,
      notes: (notes || '').trim().slice(0, 500),
      updatedAt: serverTimestamp()
    });

    for (const [movId, payload] of stockMovementWrites) {
      tx.set(doc(stockMovementsCol(uid, bizId), movId), payload);
    }

    oldTxSnaps.docs.slice(0, 50).forEach((d) => tx.delete(d.ref));
    tx.set(doc(transactionsCol(uid, bizId), randomId('tx', 12)), {
      userId: uid,
      businessId: bizId,
      txType: isSale ? 'SALE' : 'PURCHASE',
      referenceId: inv.id,
      partyId: newParty.id,
      partyName: newParty.name,
      bankAccountId: resolvedBankId,
      category: isSale ? 'Sales Bill' : 'Purchase Bill',
      amount: grandTotal,
      paymentMode: effectiveMode,
      note: `${cleanNumber} • Paid ₹${Math.round(effectivePaid)} / Bal ₹${Math.round(remaining)}`.slice(0, 500),
      txDateEpoch: safeEpoch,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  });
}

export async function deleteInvoiceAtomic(uid, bizId, invoiceId) {
  if (!invoiceId) throw new Error('Invoice ID is required.');
  const invRef = doc(invoicesCol(uid, bizId), invoiceId);
  const bizRef = businessDoc(uid, bizId);

  const [linkedTxSnaps, linkedMovSnaps] = await Promise.all([
    getDocs(query(transactionsCol(uid, bizId), where('referenceId', '==', invoiceId))),
    getDocs(query(stockMovementsCol(uid, bizId), where('referenceId', '==', invoiceId)))
  ]);

  await runTransaction(db, async (tx) => {
    const invSnap = await tx.get(invRef);
    if (!invSnap.exists()) throw new Error('Invoice not found');
    const inv = { id: invSnap.id, ...invSnap.data() };

    if (inv.status === 'ACTIVE') {
      const bizSnap = await tx.get(bizRef);
      const biz = bizSnap.exists() ? bizSnap.data() : null;
      const partyRef = doc(partiesCol(uid, bizId), inv.partyId);
      const partySnap = await tx.get(partyRef);
      const party = partySnap.exists() ? partySnap.data() : null;

      const useBank = inv.paymentMode === 'BANK' && inv.bankAccountId && (inv.paidAmount || 0) > 0;
      const bankRef = useBank ? doc(bankAccountsCol(uid, bizId), inv.bankAccountId) : null;
      const bankSnap = bankRef ? await tx.get(bankRef) : null;
      const bankAccount = bankSnap && bankSnap.exists() ? bankSnap.data() : null;

      const distinctPids = [...new Set((inv.items || []).map((i) => i.productId).filter(Boolean))];
      const prodMap = {};
      for (const pid of distinctPids) {
        const pSnap = await tx.get(doc(productsCol(uid, bizId), pid));
        if (pSnap.exists()) prodMap[pid] = { id: pSnap.id, ...pSnap.data() };
      }

      const isSale = inv.invoiceType === 'SALE';
      for (const pid of distinctPids) {
        const prod = prodMap[pid];
        if (!prod) continue;
        const qty = (inv.items || []).filter((i) => i.productId === pid).reduce((s, i) => s + (Number(i.quantity) || 0), 0);
        const delta = isSale ? qty : -qty;
        const nextStock = round2((prod.currentStock || 0) + delta);
        if (nextStock < 0) {
          throw new Error(`Insufficient stock for reversal of ${prod.name}`);
        }
        tx.update(doc(productsCol(uid, bizId), pid), {
          currentStock: nextStock,
          stockValue: round2(nextStock * (prod.avgCostPrice || 0)),
          updatedAt: serverTimestamp()
        });
      }

      if (biz && (inv.paidAmount || 0) > 0) {
        const revSign = isSale ? -1 : 1;
        let nextCash = biz.cashBalance || 0;
        let nextBankTotal = biz.totalBankBalance || 0;
        if (inv.paymentMode === 'CASH') {
          nextCash = round2(nextCash + revSign * inv.paidAmount);
        } else if (bankRef && bankAccount) {
          nextBankTotal = round2(nextBankTotal + revSign * inv.paidAmount);
          tx.update(bankRef, {
            currentBalance: round2((bankAccount.currentBalance || 0) + revSign * inv.paidAmount),
            updatedAt: serverTimestamp()
          });
        }
        tx.update(bizRef, {
          cashBalance: nextCash,
          totalBankBalance: nextBankTotal,
          updatedAt: serverTimestamp()
        });
      }

      if (party) {
        tx.update(partyRef, {
          currentBalance: round2((party.currentBalance || 0) - (inv.remainingAmount || 0)),
          totalVolume: round2(Math.max(0, (party.totalVolume || 0) - (inv.grandTotal || 0))),
          totalSettled: round2(Math.max(0, (party.totalSettled || 0) - (inv.paidAmount || 0))),
          updatedAt: serverTimestamp()
        });
      }
    }

    tx.delete(invRef);
    linkedTxSnaps.docs.slice(0, 200).forEach((d) => tx.delete(d.ref));
    linkedMovSnaps.docs.slice(0, 200).forEach((d) => tx.delete(d.ref));
  });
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

  const bizRef = businessDoc(uid, bizId);
  const partyRef = doc(partiesCol(uid, bizId), partyId);
  const useBank = paymentMode === 'BANK' && Boolean(bankAccountId);
  const bankRef = useBank ? doc(bankAccountsCol(uid, bizId), bankAccountId) : null;
  const txRef = doc(transactionsCol(uid, bizId), randomId('tx', 12));

  await runTransaction(db, async (tx) => {
    const biz = (await tx.get(bizRef)).data();
    const partySnap = await tx.get(partyRef);
    const party = { id: partySnap.id, ...partySnap.data() };
    const bankSnap = bankRef ? await tx.get(bankRef) : null;
    const bank = bankSnap && bankSnap.exists() ? { id: bankSnap.id, ...bankSnap.data() } : null;

    const sign = isReceiptFromCustomer ? 1 : -1;
    if (paymentMode === 'CASH') {
      tx.update(bizRef, {
        cashBalance: round2((biz.cashBalance || 0) + sign * amt),
        updatedAt: serverTimestamp()
      });
    } else if (bankRef && bank) {
      tx.update(bankRef, {
        currentBalance: round2((bank.currentBalance || 0) + sign * amt),
        updatedAt: serverTimestamp()
      });
      tx.update(bizRef, {
        totalBankBalance: round2((biz.totalBankBalance || 0) + sign * amt),
        updatedAt: serverTimestamp()
      });
    }

    tx.update(partyRef, {
      currentBalance: round2((party.currentBalance || 0) - amt),
      totalSettled: round2((party.totalSettled || 0) + amt),
      updatedAt: serverTimestamp()
    });

    tx.set(txRef, {
      userId: uid,
      businessId: bizId,
      txType: isReceiptFromCustomer ? 'RECEIPT' : 'PAYMENT',
      referenceId: party.id,
      partyId: party.id,
      partyName: party.name,
      bankAccountId: bank ? bank.id : '',
      category: isReceiptFromCustomer ? 'Customer Receipt' : 'Supplier Payment',
      amount: amt,
      paymentMode: useBank ? 'BANK' : 'CASH',
      note: (note || '').trim().slice(0, 500),
      txDateEpoch: Math.floor(Date.now()),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  });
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

  const bizRef = businessDoc(uid, bizId);
  const expId = randomId('exp', 12);
  const expRef = doc(expensesCol(uid, bizId), expId);
  const txRef = doc(transactionsCol(uid, bizId), randomId('tx', 12));
  const useBank = paymentMode === 'BANK' && Boolean(bankAccountId);
  const bankRef = useBank ? doc(bankAccountsCol(uid, bizId), bankAccountId) : null;
  const now = Math.floor(Date.now());

  await runTransaction(db, async (tx) => {
    const biz = (await tx.get(bizRef)).data();
    const bankSnap = bankRef ? await tx.get(bankRef) : null;
    const bank = bankSnap && bankSnap.exists() ? { id: bankSnap.id, ...bankSnap.data() } : null;

    if (useBank && bankRef && bank) {
      tx.update(bankRef, {
        currentBalance: round2((bank.currentBalance || 0) - amt),
        updatedAt: serverTimestamp()
      });
      tx.update(bizRef, {
        totalBankBalance: round2((biz.totalBankBalance || 0) - amt),
        updatedAt: serverTimestamp()
      });
    } else {
      tx.update(bizRef, {
        cashBalance: round2((biz.cashBalance || 0) - amt),
        updatedAt: serverTimestamp()
      });
    }

    const safeCat = ((category || '').trim() || 'General').slice(0, 80);
    const safeMode = useBank && bank ? 'BANK' : 'CASH';

    tx.set(expRef, {
      userId: uid,
      businessId: bizId,
      category: safeCat,
      amount: amt,
      paymentMode: safeMode,
      bankAccountId: bank ? bank.id : '',
      note: (note || '').trim().slice(0, 500),
      expenseDateEpoch: now,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    tx.set(txRef, {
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
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  });
}

export async function recordCashBankTransfer(uid, bizId, { txType, amount, bankAccountId, note = '' }) {
  const amt = round2(Number(amount) || 0);
  if (amt <= 0) throw new Error('Amount must be greater than zero.');

  const bizRef = businessDoc(uid, bizId);
  const bankRef = bankAccountId ? doc(bankAccountsCol(uid, bizId), bankAccountId) : null;
  const txRef = doc(transactionsCol(uid, bizId), randomId('tx', 12));

  await runTransaction(db, async (tx) => {
    const biz = (await tx.get(bizRef)).data();
    const bankSnap = bankRef ? await tx.get(bankRef) : null;
    const bank = bankSnap && bankSnap.exists() ? { id: bankSnap.id, ...bankSnap.data() } : null;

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

    tx.update(bizRef, {
      cashBalance: nextCash,
      totalBankBalance: nextTotalBank,
      updatedAt: serverTimestamp()
    });
    if (bankRef && bank) {
      tx.update(bankRef, {
        currentBalance: nextBankBal,
        updatedAt: serverTimestamp()
      });
    }

    tx.set(txRef, {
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
      txDateEpoch: Math.floor(Date.now()),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  });
}

export async function addBankAccount(uid, bizId, { bankName, accountLast4 = '', ifsc = '', openingBalance = 0 }) {
  const accId = randomId('bank', 10);
  const bankRef = doc(bankAccountsCol(uid, bizId), accId);
  const bizRef = businessDoc(uid, bizId);
  const safeBal = round2(Number(openingBalance) || 0);

  await runTransaction(db, async (tx) => {
    const biz = (await tx.get(bizRef)).data();
    tx.set(bankRef, {
      userId: uid,
      businessId: bizId,
      bankName: (bankName || '').trim().slice(0, 100),
      accountLast4: (accountLast4 || '').trim().slice(0, 10),
      ifsc: (ifsc || '').trim().toUpperCase().slice(0, 20),
      openingBalance: safeBal,
      currentBalance: safeBal,
      isDefault: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
    tx.update(bizRef, {
      totalBankBalance: round2((biz.totalBankBalance || 0) + safeBal),
      updatedAt: serverTimestamp()
    });
  });
}

export function buildBackupJson({ business, bankAccounts, parties, products, invoices, expenses }) {
  return JSON.stringify(
    {
      app: 'MD Business Manager',
      exportedAt: Date.now(),
      business: {
        name: business.name,
        businessType: business.businessType,
        gstin: business.gstin,
        phone: business.phone,
        address: business.address,
        cashBalance: business.cashBalance,
        totalBankBalance: business.totalBankBalance
      },
      bankAccounts: bankAccounts.map((b) => ({
        bankName: b.bankName,
        accountLast4: b.accountLast4,
        ifsc: b.ifsc,
        currentBalance: b.currentBalance
      })),
      parties: parties.map((p) => ({
        partyType: p.partyType,
        partyCode: p.partyCode,
        name: p.name,
        contactPerson: p.contactPerson,
        businessName: p.businessName,
        mobile: p.mobile,
        whatsapp: p.whatsapp,
        address: p.address,
        gstin: p.gstin,
        openingBalance: p.openingBalance,
        currentBalance: p.currentBalance,
        notes: p.notes
      })),
      products: products.map((pr) => ({
        code: pr.code,
        name: pr.name,
        category: pr.category,
        unit: pr.unit,
        purchasePrice: pr.purchasePrice,
        avgCostPrice: pr.avgCostPrice,
        salePrice: pr.salePrice,
        gstPercent: pr.gstPercent,
        openingStock: pr.openingStock,
        currentStock: pr.currentStock,
        lowStockThreshold: pr.lowStockThreshold
      })),
      invoicesCount: invoices.length,
      expensesCount: expenses.length
    },
    null,
    2
  );
}
