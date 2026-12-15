import * as cloudRepo from './repository.js';
import * as localRepo from './localRepository.js';

export const LOCAL_PC_UID = 'local_pc_owner';

function repoFor(uid) {
  return uid === LOCAL_PC_UID ? localRepo : cloudRepo;
}

export const observeUserProfile = (uid, onData, onError) => repoFor(uid).observeUserProfile(uid, onData, onError);
export const observeBusinesses = (uid, onData, onError) => repoFor(uid).observeBusinesses(uid, onData, onError);
export const observeBankAccounts = (uid, bizId, onData, onError) => repoFor(uid).observeBankAccounts(uid, bizId, onData, onError);
export const observeParties = (uid, bizId, onData, onError) => repoFor(uid).observeParties(uid, bizId, onData, onError);
export const observeProducts = (uid, bizId, onData, onError) => repoFor(uid).observeProducts(uid, bizId, onData, onError);
export const observeInvoices = (uid, bizId, onData, onError) => repoFor(uid).observeInvoices(uid, bizId, onData, onError);
export const observeTransactions = (uid, bizId, onData, onError) => repoFor(uid).observeTransactions(uid, bizId, onData, onError);
export const observeStockMovements = (uid, bizId, onData, onError) => repoFor(uid).observeStockMovements(uid, bizId, onData, onError);
export const observeExpenses = (uid, bizId, onData, onError) => repoFor(uid).observeExpenses(uid, bizId, onData, onError);

export const ensureUserProfile = (uid, displayName, email) => repoFor(uid).ensureUserProfile(uid, displayName, email);
export const updateLanguagePreference = (uid, languageCode) => repoFor(uid).updateLanguagePreference(uid, languageCode);
export const switchActiveBusiness = (uid, businessId) => repoFor(uid).switchActiveBusiness(uid, businessId);
export const createBusiness = (uid, payload) => repoFor(uid).createBusiness(uid, payload);
export const updateBusinessProfile = (uid, biz) => repoFor(uid).updateBusinessProfile(uid, biz);
export const updateInvoiceSettings = (uid, biz) => repoFor(uid).updateInvoiceSettings(uid, biz);
export const saveParty = (uid, bizId, party) => repoFor(uid).saveParty(uid, bizId, party);
export const deletePartyWithSafeguard = (uid, bizId, party) => repoFor(uid).deletePartyWithSafeguard(uid, bizId, party);
export const saveProduct = (uid, bizId, product) => repoFor(uid).saveProduct(uid, bizId, product);
export const adjustStock = (uid, bizId, productId, deltaQty, note) => repoFor(uid).adjustStock(uid, bizId, productId, deltaQty, note);
export const deleteProduct = (uid, bizId, productId) => repoFor(uid).deleteProduct(uid, bizId, productId);
export const saveInvoiceAtomic = (uid, bizId, payload) => repoFor(uid).saveInvoiceAtomic(uid, bizId, payload);
export const cancelInvoiceAtomic = (uid, bizId, invoiceId, reason) => repoFor(uid).cancelInvoiceAtomic(uid, bizId, invoiceId, reason);
export const updateInvoiceAtomic = (uid, bizId, payload) => repoFor(uid).updateInvoiceAtomic(uid, bizId, payload);
export const deleteInvoiceAtomic = (uid, bizId, invoiceId) => repoFor(uid).deleteInvoiceAtomic(uid, bizId, invoiceId);
export const recordPaymentOrReceipt = (uid, bizId, payload) => repoFor(uid).recordPaymentOrReceipt(uid, bizId, payload);
export const recordExpense = (uid, bizId, payload) => repoFor(uid).recordExpense(uid, bizId, payload);
export const recordCashBankTransfer = (uid, bizId, payload) => repoFor(uid).recordCashBankTransfer(uid, bizId, payload);
export const addBankAccount = (uid, bizId, payload) => repoFor(uid).addBankAccount(uid, bizId, payload);
export const restoreBusinessFromBackupJson = (uid, jsonText) => localRepo.restoreBusinessFromBackupJson(uid, jsonText);
export const buildBackupJson = cloudRepo.buildBackupJson;
