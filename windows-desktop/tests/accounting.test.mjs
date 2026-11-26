import test from 'node:test';
import assert from 'node:assert/strict';
import {
  amountToIndianWords,
  computeDashboardSummary,
  computeLineItem,
  computeNewWeightedAverageCost,
  computeProfitLossReport,
  escapeHtml,
  formatInr,
  round2
} from '../src/accounting.js';

test('round2 handles floating-point rounding cleanly', () => {
  assert.equal(round2(10.005), 10.01);
  assert.equal(round2(99.994), 99.99);
});

test('computeLineItem calculates GST bill and non-GST bill accurately', () => {
  const gstItem = computeLineItem({
    productId: 'p1',
    productCode: 'SKU1',
    productName: 'Cotton Fabric',
    quantity: 5,
    rate: 200,
    discountAmount: 100,
    gstPercent: 18,
    isGstBill: true,
    costAtSale: 140
  });
  assert.equal(gstItem.gstAmount, 162);
  assert.equal(gstItem.lineTotal, 1062);

  const nonGstItem = computeLineItem({
    productId: 'p1',
    productCode: 'SKU1',
    productName: 'Cotton Fabric',
    quantity: 5,
    rate: 200,
    discountAmount: 100,
    gstPercent: 18,
    isGstBill: false
  });
  assert.equal(nonGstItem.gstPercent, 0);
  assert.equal(nonGstItem.gstAmount, 0);
  assert.equal(nonGstItem.lineTotal, 900);
});

test('computeNewWeightedAverageCost computes moving average correctly', () => {
  assert.equal(computeNewWeightedAverageCost(10, 100, 10, 120), 110);
  assert.equal(computeNewWeightedAverageCost(0, 0, 5, 250), 250);
  assert.equal(computeNewWeightedAverageCost(10, 100, 0, 200), 100);
});

test('computeDashboardSummary and computeProfitLossReport match Android accounting', () => {
  const now = Date.now();
  const invoices = [
    {
      status: 'ACTIVE',
      invoiceType: 'SALE',
      invoiceDateEpoch: now,
      subtotal: 1000,
      totalDiscount: 0,
      cogsTotal: 600,
      grandTotal: 1180
    },
    {
      status: 'CANCELLED',
      invoiceType: 'SALE',
      invoiceDateEpoch: now,
      subtotal: 500,
      totalDiscount: 0,
      cogsTotal: 300,
      grandTotal: 590
    },
    {
      status: 'ACTIVE',
      invoiceType: 'PURCHASE',
      invoiceDateEpoch: now,
      subtotal: 700,
      totalDiscount: 0,
      grandTotal: 826
    }
  ];
  const parties = [
    { partyType: 'CUSTOMER', currentBalance: 500 },
    { partyType: 'SUPPLIER', currentBalance: 250 }
  ];
  const products = [
    { currentStock: 10, avgCostPrice: 60, lowStockThreshold: 5 },
    { currentStock: 0, avgCostPrice: 50, lowStockThreshold: 2 }
  ];
  const expenses = [
    { amount: 150, expenseDateEpoch: now }
  ];

  const dash = computeDashboardSummary({
    cashBalance: 1000,
    totalBankBalance: 2000,
    invoices,
    parties,
    products,
    expenses,
    nowMillis: now
  });
  assert.equal(dash.totalSale, 1180);
  assert.equal(dash.totalPurchase, 826);
  assert.equal(dash.totalDebitor, 500);
  assert.equal(dash.totalCreditor, 250);
  assert.equal(dash.stockValue, 600);
  assert.equal(dash.outOfStockCount, 1);
  assert.equal(dash.grossProfit, 400);
  assert.equal(dash.netProfit, 250);
  assert.equal(dash.totalBalance, 3000);

  const pl = computeProfitLossReport({ invoices, products, expenses, nowMillis: now });
  assert.equal(pl.totalSales, 1000);
  assert.equal(pl.costOfGoodsSold, 600);
  assert.equal(pl.grossProfit, 400);
  assert.equal(pl.netProfit, 250);
  assert.equal(pl.closingStockValue, 600);
});

test('amountToIndianWords, formatInr, and escapeHtml format safely', () => {
  assert.equal(amountToIndianWords(0), 'Zero Rupees');
  assert.equal(amountToIndianWords(125400), 'One Lakh Twenty Five Thousand Four Hundred Rupees');
  assert.equal(formatInr(1250), '₹1,250');
  assert.equal(escapeHtml('<script>"test"</script>'), '&lt;script&gt;&quot;test&quot;&lt;/script&gt;');
});
