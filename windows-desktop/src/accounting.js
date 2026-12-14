export function round2(value) {
  const num = Number(value) || 0;
  return Math.round((num + Number.EPSILON) * 100) / 100;
}

export function formatInr(amount) {
  const val = round2(amount);
  const abs = Math.abs(val);
  const sign = val < 0 ? '-' : '';
  return `${sign}₹${abs.toLocaleString('en-IN', {
    minimumFractionDigits: abs % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2
  })}`;
}

export function formatPlainNumber(amount) {
  const val = round2(amount);
  return val.toLocaleString('en-IN', {
    minimumFractionDigits: val % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2
  });
}

export function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function computeLineItem({
  productId,
  productCode,
  productName,
  unit = 'Pcs',
  quantity,
  rate,
  discountAmount = 0,
  gstPercent = 0,
  isGstBill = true,
  costAtSale = 0
}) {
  const q = Math.max(0, Number(quantity) || 0);
  const r = Math.max(0, Number(rate) || 0);
  const gross = Math.max(0, q * r);
  const safeDiscount = Math.min(Math.max(0, Number(discountAmount) || 0), gross);
  const taxable = Math.max(0, gross - safeDiscount);
  const effectiveGstPct = isGstBill ? Math.min(Math.max(0, Number(gstPercent) || 0), 100) : 0;
  const gstAmount = round2(taxable * (effectiveGstPct / 100));
  const lineTotal = round2(taxable + gstAmount);
  return {
    productId: String(productId || ''),
    productCode: String(productCode || ''),
    productName: String(productName || ''),
    unit: String(unit || 'Pcs'),
    quantity: q,
    rate: r,
    discountAmount: round2(safeDiscount),
    gstPercent: effectiveGstPct,
    gstAmount,
    costAtSale: Number(costAtSale) || 0,
    lineTotal
  };
}

export function computeNewWeightedAverageCost(
  existingQty,
  existingAvgCost,
  incomingQty,
  incomingUnitCost
) {
  if (incomingQty <= 0) return Number(existingAvgCost) || 0;
  const safeExistingQty = Math.max(0, Number(existingQty) || 0);
  const totalQty = safeExistingQty + incomingQty;
  if (totalQty <= 0) return Number(incomingUnitCost) || 0;
  const totalValue =
    safeExistingQty * (Number(existingAvgCost) || 0) +
    incomingQty * (Number(incomingUnitCost) || 0);
  return round2(totalValue / totalQty);
}

export function startOfDayMillis(epoch = Date.now()) {
  const d = new Date(epoch);
  d.setHours(0, 0, 0, 0);
  return d.getTime();
}

export function startOfWeekMillis(epoch = Date.now()) {
  const d = new Date(startOfDayMillis(epoch));
  d.setDate(d.getDate() - d.getDay());
  return d.getTime();
}

export function startOfMonthMillis(epoch = Date.now()) {
  const d = new Date(startOfDayMillis(epoch));
  d.setDate(1);
  return d.getTime();
}

export function startOfYearMillis(epoch = Date.now()) {
  const d = new Date(startOfDayMillis(epoch));
  d.setMonth(0, 1);
  return d.getTime();
}

export function toInputDateValue(epoch = Date.now()) {
  const d = new Date(epoch > 0 ? epoch : Date.now());
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function fromInputDateValue(dateStr) {
  if (!dateStr || typeof dateStr !== 'string') return Date.now();
  const parts = dateStr.split('-').map(Number);
  if (parts.length !== 3 || parts.some((n) => Number.isNaN(n))) return Date.now();
  const [y, m, day] = parts;
  const d = new Date(y, m - 1, day, 12, 0, 0, 0);
  return Number.isNaN(d.getTime()) ? Date.now() : d.getTime();
}

export function computeDashboardSummary({
  cashBalance = 0,
  totalBankBalance = 0,
  invoices = [],
  parties = [],
  products = [],
  expenses = [],
  nowMillis = Date.now()
}) {
  const active = invoices.filter((i) => i.status === 'ACTIVE');
  const sales = active.filter((i) => i.invoiceType === 'SALE');
  const purchases = active.filter((i) => i.invoiceType === 'PURCHASE');

  const totalSale = round2(sales.reduce((s, i) => s + (i.grandTotal || 0), 0));
  const totalPurchase = round2(purchases.reduce((s, i) => s + (i.grandTotal || 0), 0));
  const cogsTotal = round2(sales.reduce((s, i) => s + (i.cogsTotal || 0), 0));
  const salesNetOfTax = round2(
    sales.reduce((s, i) => s + Math.max(0, (i.subtotal || 0) - (i.totalDiscount || 0)), 0)
  );
  const totalExpense = round2(expenses.reduce((s, e) => s + (e.amount || 0), 0));

  const grossProfit = round2(salesNetOfTax - cogsTotal);
  const netProfit = round2(grossProfit - totalExpense);

  const weekStart = startOfWeekMillis(nowMillis);
  const thisWeekSale = round2(
    sales
      .filter((i) => (i.invoiceDateEpoch || 0) >= weekStart)
      .reduce((s, i) => s + (i.grandTotal || 0), 0)
  );

  const totalDebitor = round2(
    parties
      .filter((p) => p.partyType === 'CUSTOMER' && (p.currentBalance || 0) > 0)
      .reduce((s, p) => s + p.currentBalance, 0)
  );
  const totalCreditor = round2(
    parties
      .filter((p) => p.partyType === 'SUPPLIER' && (p.currentBalance || 0) > 0)
      .reduce((s, p) => s + p.currentBalance, 0)
  );

  const totalStockCount = round2(
    products.reduce((s, p) => s + Math.max(0, p.currentStock || 0), 0)
  );
  const stockValue = round2(
    products.reduce((s, p) => s + Math.max(0, (p.currentStock || 0) * (p.avgCostPrice || 0)), 0)
  );
  const outOfStockCount = products.filter((p) => (p.currentStock || 0) <= 0).length;
  const lowStockCount = products.filter(
    (p) => (p.currentStock || 0) > 0 && (p.currentStock || 0) <= (p.lowStockThreshold || 0)
  ).length;

  return {
    totalSale,
    totalPurchase,
    totalDebitor,
    totalCreditor,
    totalExpense,
    totalStockCount,
    totalProductsCount: products.length,
    lowStockCount,
    outOfStockCount,
    stockValue,
    thisWeekSale,
    cashBalance: round2(cashBalance),
    bankBalance: round2(totalBankBalance),
    totalBalance: round2(cashBalance + totalBankBalance),
    netProfit,
    grossProfit,
    cogsTotal
  };
}

export function computeProfitLossReport({
  invoices = [],
  products = [],
  expenses = [],
  nowMillis = Date.now()
}) {
  const active = invoices.filter((i) => i.status === 'ACTIVE');
  const sales = active.filter((i) => i.invoiceType === 'SALE');
  const purchases = active.filter((i) => i.invoiceType === 'PURCHASE');

  const totalSales = round2(
    sales.reduce((s, i) => s + Math.max(0, (i.subtotal || 0) - (i.totalDiscount || 0)), 0)
  );
  const totalPurchases = round2(
    purchases.reduce((s, i) => s + Math.max(0, (i.subtotal || 0) - (i.totalDiscount || 0)), 0)
  );
  const cogs = round2(sales.reduce((s, i) => s + (i.cogsTotal || 0), 0));
  const grossProfit = round2(totalSales - cogs);
  const totalExpenses = round2(expenses.reduce((s, e) => s + (e.amount || 0), 0));
  const netProfit = round2(grossProfit - totalExpenses);

  const profitSince = (startEpoch) => {
    const s = sales.filter((i) => (i.invoiceDateEpoch || 0) >= startEpoch);
    const e = expenses.filter((ex) => (ex.expenseDateEpoch || 0) >= startEpoch);
    const rev = s.reduce((acc, i) => acc + Math.max(0, (i.subtotal || 0) - (i.totalDiscount || 0)), 0);
    const c = s.reduce((acc, i) => acc + (i.cogsTotal || 0), 0);
    const exp = e.reduce((acc, ex) => acc + (ex.amount || 0), 0);
    return round2(rev - c - exp);
  };

  const closingStockValue = round2(
    products.reduce((s, p) => s + Math.max(0, (p.currentStock || 0) * (p.avgCostPrice || 0)), 0)
  );

  return {
    totalSales,
    totalPurchases,
    costOfGoodsSold: cogs,
    grossProfit,
    totalExpenses,
    netProfit,
    dailyProfit: profitSince(startOfDayMillis(nowMillis)),
    monthlyProfit: profitSince(startOfMonthMillis(nowMillis)),
    yearlyProfit: profitSince(startOfYearMillis(nowMillis)),
    closingStockValue
  };
}

const ONES = [
  '', 'One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine',
  'Ten', 'Eleven', 'Twelve', 'Thirteen', 'Fourteen', 'Fifteen', 'Sixteen',
  'Seventeen', 'Eighteen', 'Nineteen'
];
const TENS = ['', '', 'Twenty', 'Thirty', 'Forty', 'Fifty', 'Sixty', 'Seventy', 'Eighty', 'Ninety'];

function twoDigits(n) {
  if (n < 20) return ONES[n];
  return `${TENS[Math.floor(n / 10)]}${n % 10 ? ' ' + ONES[n % 10] : ''}`.trim();
}

function threeDigits(n) {
  const h = Math.floor(n / 100);
  const rest = n % 100;
  const parts = [];
  if (h > 0) parts.push(`${ONES[h]} Hundred`);
  if (rest > 0) parts.push(twoDigits(rest));
  return parts.join(' ').trim();
}

export function amountToIndianWords(amount) {
  const rounded = Math.round(Math.max(0, Number(amount) || 0));
  if (rounded === 0) return 'Zero Rupees';
  let n = rounded;
  const parts = [];
  const crore = Math.floor(n / 10000000);
  n %= 10000000;
  const lakh = Math.floor(n / 100000);
  n %= 100000;
  const thousand = Math.floor(n / 1000);
  n %= 1000;
  if (crore > 0) parts.push(`${threeDigits(crore)} Crore`);
  if (lakh > 0) parts.push(`${twoDigits(lakh)} Lakh`);
  if (thousand > 0) parts.push(`${twoDigits(thousand)} Thousand`);
  if (n > 0) parts.push(threeDigits(n));
  return `${parts.join(' ').trim()} Rupees`;
}
