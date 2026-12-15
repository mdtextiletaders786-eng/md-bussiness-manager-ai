import test from 'node:test';
import assert from 'node:assert/strict';
import {
  createBusiness,
  saveParty,
  saveProduct,
  saveInvoiceAtomic,
  updateInvoiceAtomic,
  deleteInvoiceAtomic,
  recordPaymentOrReceipt,
  recordExpense,
  observeBusinesses,
  observeProducts,
  observeParties,
  observeInvoices
} from '../src/localRepository.js';

test('Offline PC Vault supports full business, party, stock, invoice, edit, and delete flow', async () => {
  const uid = 'local_pc_owner';
  const bizId = await createBusiness(uid, {
    name: 'MD Textile PC',
    openingCash: 5000,
    openingBankBalance: 10000
  });
  assert.ok(bizId.startsWith('biz_'));

  const custId = await saveParty(uid, bizId, {
    partyType: 'CUSTOMER',
    name: 'Ayan Traders',
    openingBalance: 0
  });
  const prodId = await saveProduct(uid, bizId, {
    name: 'Cotton Suit',
    purchasePrice: 400,
    salePrice: 600,
    gstPercent: 5,
    openingStock: 20
  });

  const invId = await saveInvoiceAtomic(uid, bizId, {
    invoiceType: 'SALE',
    invoiceNumber: 'INV-1',
    partyId: custId,
    isGstBill: false,
    items: [{ productId: prodId, quantity: 5, rate: 600, discountAmount: 0, gstPercent: 0 }],
    paidAmount: 2000,
    paymentMode: 'CASH'
  });

  let latestBiz = null;
  let latestProd = null;
  let latestParty = null;
  let latestInv = null;
  const u1 = observeBusinesses(uid, (list) => { latestBiz = list.find((b) => b.id === bizId); });
  const u2 = observeProducts(uid, bizId, (list) => { latestProd = list.find((p) => p.id === prodId); });
  const u3 = observeParties(uid, bizId, (list) => { latestParty = list.find((p) => p.id === custId); });
  const u4 = observeInvoices(uid, bizId, (list) => { latestInv = list.find((i) => i.id === invId); });
  await new Promise((r) => setTimeout(r, 20));

  assert.equal(latestProd.currentStock, 15);
  assert.equal(latestBiz.cashBalance, 7000);
  assert.equal(latestParty.currentBalance, 1000);
  assert.equal(latestInv.grandTotal, 3000);

  await updateInvoiceAtomic(uid, bizId, {
    invoiceId: invId,
    invoiceNumber: 'INV-1',
    partyId: custId,
    isGstBill: false,
    items: [{ productId: prodId, quantity: 3, rate: 600, discountAmount: 0, gstPercent: 0 }],
    paidAmount: 1000,
    paymentMode: 'CASH'
  });
  await new Promise((r) => setTimeout(r, 20));
  assert.equal(latestProd.currentStock, 17);
  assert.equal(latestBiz.cashBalance, 6000);
  assert.equal(latestParty.currentBalance, 800);

  await recordPaymentOrReceipt(uid, bizId, {
    isReceiptFromCustomer: true,
    partyId: custId,
    amount: 300,
    paymentMode: 'CASH'
  });
  await recordExpense(uid, bizId, { category: 'Tea', amount: 100, paymentMode: 'CASH' });
  await new Promise((r) => setTimeout(r, 20));
  assert.equal(latestParty.currentBalance, 500);
  assert.equal(latestBiz.cashBalance, 6200);

  await deleteInvoiceAtomic(uid, bizId, invId);
  await new Promise((r) => setTimeout(r, 20));
  assert.equal(latestProd.currentStock, 20);
  assert.equal(latestInv, undefined);

  u1(); u2(); u3(); u4();
});
