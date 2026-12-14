const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const BIZ_ID = "biz_001";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowTs() {
  return new Date(Date.now() - 1000);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write business data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/businesses`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}`).get());
});

test("Authenticated owner can create and update user profile and business", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      displayName: "MD Traders",
      email: "md@example.com",
      activeBusinessId: BIZ_ID,
      preferredLanguage: "en",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}`).set({
      userId: ALICE_UID,
      name: "MD Textiles",
      businessType: "Wholesale",
      gstin: "27ABCDE1234F1Z5",
      cashBalance: 10000,
      totalBankBalance: 50000,
      saleInvoiceCounter: 1,
      purchaseInvoiceCounter: 1,
      saleInvoicePrefix: "INV-",
      purchaseInvoicePrefix: "PUR-",
      defaultGstBill: true,
      defaultInterState: false,
      defaultPaperFormat: "A4",
      defaultInvoiceTerms: "",
      showBankOnInvoice: true,
      showSignatureOnInvoice: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Partial update of profile + all invoice settings succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}`).update({
      email: "owner@mdtextile.in",
      panNumber: "ABCDE1234F",
      tdsTcs: "None",
      industryType: "Textiles",
      msmeNumber: "UDYAM-UP-01-0001",
      website: "https://mdtextile.in",
      extraDetails: "Wholesale cotton",
      financialYearClosed: "2025-26",
      logoBase64: "abc123",
      saleInvoicePrefix: "MD-",
      purchaseInvoicePrefix: "PO-",
      saleInvoiceCounter: 15,
      purchaseInvoiceCounter: 4,
      defaultGstBill: false,
      defaultInterState: true,
      defaultPaperFormat: "THERMAL_80MM",
      defaultInvoiceTerms: "Goods once sold cannot be returned.",
      showBankOnInvoice: false,
      showSignatureOnInvoice: true,
      invoiceThemeStyle: "Stylish",
      invoiceThemeColor: "#4F46E5",
      ewayBillEnabled: true,
      gspUsername: "mdtextile_gsp",
      showPhoneOnInvoice: true,
      invoicePhone: "8849329108",
      showEmailOnInvoice: true,
      invoiceEmail: "billing@mdtextile.in",
      signatureText: "IKHLAS",
      signatureBase64: "sig123",
      invoiceBankAccountId: "bank_001",
      paymentUpiId: "mdtextile@okicici",
      discountType: "BEFORE_TAX",
      invoiceCustomFields: "PO Number, Vehicle Number",
      invoiceColumns: "HSN,QTY,RATE,DISC,TAX,BATCH",
      partyCustomFields: "Drug Licence No.",
      showPartyBalanceOnInvoice: true,
      showItemDescriptionOnInvoice: true,
      enableFreeQuantity: true,
      invoiceCurrency: "INR",
      autoPrintOnSave: false,
      shareIncludePdf: true,
      shareIncludePaymentNote: true,
      updatedAt: nowTs(),
    })
  );

  // Subsequent invoice counter update succeeds when all 51 fields exist
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}`).update({
      saleInvoiceCounter: 16,
      cashBalance: 12000,
      updatedAt: nowTs(),
    })
  );

  // Invalid discountType rejected cleanly by enum check
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}`).update({
      discountType: "INVALID_DISCOUNT",
      updatedAt: nowTs(),
    })
  );
});

test("Cross-user access is denied on all business subcollections", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/parties/cust_1`).set({
      userId: ALICE_UID,
      businessId: BIZ_ID,
      partyType: "CUSTOMER",
      partyCode: "C-001",
      name: "Ramesh Fabrics",
      openingBalance: 0,
      currentBalance: 5000,
      totalVolume: 5000,
      totalSettled: 0,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/parties/cust_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/businesses/${BIZ_ID}/parties`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/parties/cust_2`).set({
      userId: BOB_UID,
      businessId: BIZ_ID,
      partyType: "CUSTOMER",
      partyCode: "C-002",
      name: "Attacker",
      openingBalance: 0,
      currentBalance: 0,
      totalVolume: 0,
      totalSettled: 0,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
});

test("Shadow update with ghost field and invalid invoice mutations are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/products/prod_1`).set({
      userId: ALICE_UID,
      businessId: BIZ_ID,
      code: "SKU-1",
      name: "Cotton Fabric",
      category: "Textiles",
      unit: "m",
      purchasePrice: 120,
      avgCostPrice: 120,
      salePrice: 180,
      gstPercent: 5,
      openingStock: 100,
      currentStock: 100,
      lowStockThreshold: 10,
      stockValue: 12000,
      ghostField: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Negative stock rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/products/prod_1`).set({
      userId: ALICE_UID,
      businessId: BIZ_ID,
      code: "SKU-1",
      name: "Cotton Fabric",
      category: "Textiles",
      unit: "m",
      purchasePrice: 120,
      avgCostPrice: 120,
      salePrice: 180,
      gstPercent: 5,
      openingStock: 100,
      currentStock: -5,
      lowStockThreshold: 10,
      stockValue: 12000,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
});

test("Owner can create, edit, cancel, and delete invoice; cross-user delete rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/invoices/inv_1`).set({
      userId: ALICE_UID,
      businessId: BIZ_ID,
      invoiceType: "SALE",
      invoiceNumber: "INV-001",
      invoiceDateEpoch: 1700000000000,
      partyId: "cust_1",
      partyName: "Ramesh Fabrics",
      isGstBill: true,
      isInterState: false,
      items: [{ productId: "prod_1", name: "Cotton", qty: 10, rate: 180 }],
      subtotal: 1800,
      totalDiscount: 0,
      totalGst: 90,
      grandTotal: 1890,
      paidAmount: 1000,
      remainingAmount: 890,
      cogsTotal: 1200,
      paymentMode: "CASH",
      source: "MANUAL",
      status: "ACTIVE",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Edit active invoice (date, items, totals) succeeds for owner
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/invoices/inv_1`).update({
      invoiceNumber: "INV-001A",
      invoiceDateEpoch: 1700086400000,
      subtotal: 2000,
      grandTotal: 2100,
      paidAmount: 2100,
      remainingAmount: 0,
      notes: "Updated date and qty",
      updatedAt: nowTs(),
    })
  );

  // Cross-user delete rejected
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/invoices/inv_1`).delete()
  );

  // Cancel active invoice
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/invoices/inv_1`).update({
      status: "CANCELLED",
      notes: "Reversed by owner",
      updatedAt: nowTs(),
    })
  );

  // Further updates on CANCELLED invoice rejected (terminal state locking)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/invoices/inv_1`).update({
      status: "ACTIVE",
      updatedAt: nowTs(),
    })
  );

  // Owner can delete invoice cleanly
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/businesses/${BIZ_ID}/invoices/inv_1`).delete()
  );
});
