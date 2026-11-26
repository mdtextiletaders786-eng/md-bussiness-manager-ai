import { amountToIndianWords, escapeHtml, formatPlainNumber } from './accounting.js';

function cornerSvg() {
  return `
    <svg viewBox="0 0 64 64" width="38" height="38" fill="none" xmlns="http://www.w3.org/2000/svg">
      <path d="M4 44 C4 20, 20 4, 44 4" stroke="#D4AF37" stroke-width="2.4" stroke-linecap="round"/>
      <path d="M8 28 C12 16, 16 12, 28 8" stroke="#D4AF37" stroke-width="1.6" stroke-linecap="round"/>
      <circle cx="14" cy="14" r="2.5" fill="#D4AF37"/>
      <path d="M4 18 C10 18, 12 12, 12 4" stroke="#D4AF37" stroke-width="1.5" stroke-linecap="round"/>
    </svg>
  `;
}

export function renderThemedInvoiceHtml({ business, invoice, party, bankAccounts = [] }) {
  const b = business || {};
  const inv = invoice || {};
  const p = party || {};
  const isGst = inv.isGstBill !== false;
  const isInterState = Boolean(inv.isInterState);
  const accent = /^#[0-9A-Fa-f]{6}$/.test(b.invoiceThemeColor || '') ? b.invoiceThemeColor : '#C9A227';

  const dateText = new Date(inv.invoiceDateEpoch || Date.now()).toLocaleDateString('en-GB');
  const displayPhone = (b.showPhoneOnInvoice !== false) ? (b.invoicePhone || b.phone || '') : '';
  const displayEmail = (b.showEmailOnInvoice !== false) ? (b.invoiceEmail || b.email || '') : '';
  const bankAcc =
    bankAccounts.find((x) => x.id === (inv.bankAccountId || b.invoiceBankAccountId)) ||
    bankAccounts.find((x) => x.isDefault) ||
    bankAccounts[0] ||
    null;

  const items = Array.isArray(inv.items) ? inv.items : [];
  const totalQty = items.reduce((s, i) => s + (i.quantity || 0), 0);
  const totalDisc = inv.totalDiscount || 0;
  const totalTax = inv.totalGst || 0;
  const grandTotal = inv.grandTotal || 0;
  const paidAmount = inv.paidAmount || 0;
  const taxableTotal = Math.max(0, (inv.subtotal || 0) - totalDisc);

  const logoSrc = b.logoBase64
    ? (b.logoBase64.startsWith('data:') ? b.logoBase64 : `data:image/png;base64,${b.logoBase64}`)
    : '';
  const sigSrc = b.signatureBase64
    ? (b.signatureBase64.startsWith('data:') ? b.signatureBase64 : `data:image/png;base64,${b.signatureBase64}`)
    : '';

  const rowsHtml = items.map((item, idx) => {
    const discPct = (item.quantity * item.rate) > 0
      ? Math.round((item.discountAmount / (item.quantity * item.rate)) * 100)
      : 0;
    return `
      <tr>
        <td class="c-center">${idx + 1}</td>
        <td>
          <div class="item-title">${escapeHtml(item.productName)}</div>
          ${item.productCode ? `<div class="item-sub">Code: ${escapeHtml(item.productCode)}</div>` : ''}
        </td>
        <td class="c-center">${escapeHtml(item.productCode || '-')}</td>
        <td class="c-center">${formatPlainNumber(item.quantity)} ${escapeHtml(item.unit || 'PCS')}</td>
        <td class="c-right">${formatPlainNumber(item.rate)}</td>
        <td class="c-right">${formatPlainNumber(item.discountAmount)}${discPct > 0 ? `<div class="sub-pct">(${discPct}%)</div>` : ''}</td>
        <td class="c-right">${isGst ? `${formatPlainNumber(item.gstAmount)}<div class="sub-pct">(${formatPlainNumber(item.gstPercent)}%)</div>` : '0'}</td>
        <td class="c-right strong">${formatPlainNumber(item.lineTotal)}</td>
      </tr>
    `;
  }).join('');

  return `
    <div class="themed-invoice-sheet" style="--inv-accent:${escapeHtml(accent)};">
      <div class="corner tl">${cornerSvg()}</div>
      <div class="corner tr">${cornerSvg()}</div>
      <div class="corner bl">${cornerSvg()}</div>
      <div class="corner br">${cornerSvg()}</div>

      <div class="inv-top-header">
        <div class="inv-logo-wrap">
          ${logoSrc ? `<img src="${logoSrc}" alt="Business Logo" />` : `<div class="inv-logo-fallback">${escapeHtml((b.name || 'MD').slice(0, 2).toUpperCase())}</div>`}
        </div>
        <div class="inv-biz-info">
          <div class="inv-biz-name">${escapeHtml((b.name || 'MD Business').toUpperCase())}</div>
          ${displayPhone ? `<div class="inv-biz-meta">📞 ${escapeHtml(displayPhone)}</div>` : ''}
          ${b.address ? `<div class="inv-biz-meta">📍 ${escapeHtml(b.address)}</div>` : ''}
          ${displayEmail ? `<div class="inv-biz-meta">✉️ ${escapeHtml(displayEmail)}</div>` : ''}
          ${isGst && b.gstin ? `<div class="inv-biz-meta"><strong>GSTIN:</strong> ${escapeHtml(b.gstin)}</div>` : ''}
        </div>
        <div class="inv-title-col">
          <div class="inv-doc-title">${isGst ? 'TAX INVOICE' : 'BILL OF SUPPLY'}</div>
          <div class="inv-recipient-tag">${isGst ? 'ORIGINAL FOR RECIPIENT' : 'WITHOUT GST'}</div>
        </div>
      </div>

      <div class="inv-gold-divider"></div>

      <div class="inv-meta-strip">
        <div>
          <div class="meta-lbl">Invoice No.</div>
          <div class="meta-val">${escapeHtml(inv.invoiceNumber || '1')}</div>
        </div>
        <div>
          <div class="meta-lbl">Invoice Date</div>
          <div class="meta-val">${escapeHtml(dateText)}</div>
        </div>
        <div>
          <div class="meta-lbl">Payment Mode</div>
          <div class="meta-val">${escapeHtml(inv.paymentMode || 'CASH')}</div>
        </div>
      </div>

      <div class="inv-party-grid">
        <div class="party-col left">
          <div class="party-sec-lbl">${inv.invoiceType === 'PURCHASE' ? 'Supplier / From' : 'Bill To'}</div>
          <div class="party-name">${escapeHtml(inv.partyName || p.name || 'Walk-in Party')}</div>
          ${p.address ? `<div class="party-txt">${escapeHtml(p.address)}</div>` : ''}
          ${(inv.partyMobile || p.mobile) ? `<div class="party-txt"><strong>Mobile</strong> ${escapeHtml(inv.partyMobile || p.mobile)}</div>` : ''}
          ${isGst && p.gstin ? `<div class="party-txt"><strong>GSTIN</strong> ${escapeHtml(p.gstin)}</div>` : ''}
        </div>
        <div class="party-col right">
          <div class="party-sec-lbl">Ship To</div>
          <div class="party-txt">${escapeHtml(p.address || inv.partyName || 'Same as Billing Address')}</div>
        </div>
      </div>

      <table class="inv-items-table">
        <thead>
          <tr>
            <th class="c-center" style="width:42px;">No</th>
            <th>Items</th>
            <th class="c-center" style="width:80px;">HSN No.</th>
            <th class="c-center" style="width:82px;">Qty.</th>
            <th class="c-right" style="width:76px;">Rate</th>
            <th class="c-right" style="width:78px;">Disc.</th>
            <th class="c-right" style="width:78px;">${isGst ? 'Tax' : 'GST'}</th>
            <th class="c-right" style="width:94px;">Total</th>
          </tr>
        </thead>
        <tbody>
          ${rowsHtml || '<tr><td colspan="8" class="c-center" style="padding:18px;color:#64748b;">No line items</td></tr>'}
        </tbody>
      </table>

      <div class="inv-bottom-push">
        <div class="inv-subtotal-bar">
          <div class="sub-lbl">SUBTOTAL</div>
          <div class="sub-cells">
            <span>Qty: ${formatPlainNumber(totalQty)}</span>
            <span>Disc: ₹${formatPlainNumber(totalDisc)}</span>
            ${isGst ? `<span>Tax: ₹${formatPlainNumber(totalTax)}</span>` : '<span>Without GST</span>'}
            <span class="sub-grand">₹${formatPlainNumber(grandTotal)}</span>
          </div>
        </div>

        <div class="inv-footer-area">
          <div class="inv-footer-left">
            ${inv.notes ? `<div class="ftr-block"><div class="ftr-hdr">Notes</div><div class="ftr-txt">${escapeHtml(inv.notes)}</div></div>` : ''}
            <div class="ftr-block">
              <div class="ftr-hdr">Terms &amp; Conditions</div>
              <div class="ftr-txt">${escapeHtml(b.defaultInvoiceTerms || '1. Goods once sold will not be taken back or exchanged.\n2. All disputes subject to local jurisdiction only.').replace(/\n/g, '<br/>')}</div>
            </div>
            ${b.showBankOnInvoice !== false && (bankAcc || b.paymentUpiId) ? `
              <div class="ftr-block">
                <div class="ftr-hdr">Bank &amp; Payment Details</div>
                ${bankAcc ? `<div class="ftr-txt">${escapeHtml(bankAcc.bankName)}${bankAcc.accountLast4 ? ` (•••• ${escapeHtml(bankAcc.accountLast4)})` : ''}${bankAcc.ifsc ? ` • IFSC: ${escapeHtml(bankAcc.ifsc)}` : ''}</div>` : ''}
                ${b.paymentUpiId ? `<div class="ftr-txt">UPI ID: <strong>${escapeHtml(b.paymentUpiId)}</strong></div>` : ''}
              </div>
            ` : ''}
          </div>

          <div class="inv-footer-right">
            <div class="sum-row"><span>Taxable Amount</span><span>₹${formatPlainNumber(taxableTotal)}</span></div>
            ${isGst ? (
              isInterState
                ? `<div class="sum-row"><span>IGST</span><span>₹${formatPlainNumber(totalTax)}</span></div>`
                : `<div class="sum-row"><span>CGST</span><span>₹${formatPlainNumber(totalTax / 2)}</span></div>
                   <div class="sum-row"><span>SGST</span><span>₹${formatPlainNumber(totalTax / 2)}</span></div>`
            ) : ''}
            <div class="sum-row total-line"><span>Total Amount</span><span>₹${formatPlainNumber(grandTotal)}</span></div>
            <div class="sum-row"><span>Received Amount</span><span>₹${formatPlainNumber(paidAmount)}</span></div>
            <div class="sum-row"><span>Balance Due</span><span>₹${formatPlainNumber(inv.remainingAmount || 0)}</span></div>

            <div class="words-block">
              <div class="ftr-hdr">Total Amount (in words)</div>
              <div class="ftr-txt">${escapeHtml(amountToIndianWords(grandTotal))}</div>
            </div>

            ${b.showSignatureOnInvoice !== false ? `
              <div class="sig-box">
                ${sigSrc ? `<img src="${sigSrc}" alt="Signature" class="sig-img" />` : `<div class="sig-script">${escapeHtml(b.signatureText || b.name || '')}</div>`}
                <div class="sig-lbl">Signature</div>
                <div class="sig-biz">${escapeHtml((b.name || 'MD BUSINESS').toUpperCase())}</div>
              </div>
            ` : ''}
          </div>
        </div>
      </div>
    </div>
  `;
}
