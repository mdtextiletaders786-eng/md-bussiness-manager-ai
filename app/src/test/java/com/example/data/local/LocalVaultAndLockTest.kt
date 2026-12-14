package com.example.data.local

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AppLanguage
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.Product
import com.example.ui.auth.AppLockMode
import com.example.ui.auth.AppLockScreen
import com.example.ui.settings.VaultSecurityScreen
import com.example.ui.theme.MDBusinessManagerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class LocalVaultAndLockTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var vaultDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        vaultDir = File(context.filesDir, VaultCrypto.VAULT_FOLDER_NAME)
        vaultDir.deleteRecursively()
    }

    @Test
    fun encryptedVault_storesImmediatelyInAppNamedFolder_withoutPlaintextLeak() = runBlocking {
        val repo1 = LocalEncryptedVaultRepository(context)
        val uid = LocalEncryptedVaultRepository.LOCAL_OWNER_UID

        repo1.ensureUserProfile(uid, "Owner", "")
        val bizId = repo1.createBusiness(
            uid = uid,
            name = "Taj Secret Enterprises",
            businessType = "Wholesale",
            gstin = "27AABCU9603R1ZM",
            phone = "9876543210",
            address = "Mumbai",
            openingCash = 10000.0,
            openingBankName = "SBI",
            openingBankBalance = 25000.0
        )

        // Verify dedicated app-named folder + .nomedia + encrypted vault file exist immediately
        assertTrue("MD Business Manager folder must exist", vaultDir.exists() && vaultDir.isDirectory)
        assertEquals("MD Business Manager", vaultDir.name)
        assertTrue(".nomedia must exist inside folder", File(vaultDir, ".nomedia").exists())

        val vaultFile = File(vaultDir, LocalEncryptedVaultRepository.VAULT_DATA_FILENAME)
        assertTrue("Encrypted vault file must exist immediately after write", vaultFile.exists() && vaultFile.length() > 32L)

        // Verify raw file bytes on disk do NOT contain plaintext business name
        val rawDiskText = vaultFile.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("Vault file must be encrypted, not plaintext", rawDiskText.contains("Taj Secret Enterprises"))

        val custId = repo1.saveParty(
            uid,
            bizId,
            Party(partyType = PartyType.CUSTOMER.value, name = "Ramesh Kirana", mobile = "9988776655")
        )
        val prodId = repo1.saveProduct(
            uid,
            bizId,
            Product(
                code = "RICE-1",
                name = "Basmati Rice 25kg",
                unit = "Bag",
                purchasePrice = 1800.0,
                salePrice = 2200.0,
                gstPercent = 5.0,
                openingStock = 20.0
            )
        )

        val invId = repo1.saveInvoiceAtomic(
            uid = uid,
            bizId = bizId,
            invoiceType = InvoiceType.SALE,
            invoiceNumber = "INV-201",
            invoiceDateEpoch = 1_760_000_000_000L,
            partyId = custId,
            isGstBill = true,
            isInterState = false,
            items = listOf(
                InvoiceLineItem(
                    productId = prodId,
                    productName = "Basmati Rice 25kg",
                    unit = "Bag",
                    quantity = 2.0,
                    rate = 2200.0,
                    gstPercent = 5.0
                )
            ),
            paidAmount = 4000.0,
            paymentMode = PaymentMode.CASH,
            bankAccountId = "",
            source = "MANUAL",
            notes = "Instant local save"
        )

        // Create a brand new repository instance reading ONLY from the encrypted mobile folder
        val repo2 = LocalEncryptedVaultRepository(context)
        val businesses = repo2.observeBusinesses(uid).first()
        val products = repo2.observeProducts(uid, bizId).first()
        val invoices = repo2.observeInvoices(uid, bizId).first()
        val parties = repo2.observeParties(uid, bizId).first()

        assertEquals(1, businesses.size)
        assertEquals("Taj Secret Enterprises", businesses.first().name)
        assertEquals(14000.0, businesses.first().cashBalance, 0.01) // 10000 + 4000 paid
        assertEquals(18.0, products.first { it.id == prodId }.currentStock, 0.01)
        assertEquals(1, invoices.size)
        assertEquals(invId, invoices.first().id)
        assertEquals(620.0, parties.first { it.id == custId }.currentBalance, 0.01) // 4620 - 4000

        // Edit invoice and verify instant disk persistence
        repo2.updateInvoiceAtomic(
            uid = uid,
            bizId = bizId,
            invoiceId = invId,
            invoiceNumber = "INV-201",
            invoiceDateEpoch = 1_760_050_000_000L,
            partyId = custId,
            isGstBill = true,
            isInterState = false,
            items = listOf(
                InvoiceLineItem(
                    productId = prodId,
                    productName = "Basmati Rice 25kg",
                    unit = "Bag",
                    quantity = 5.0,
                    rate = 2200.0,
                    gstPercent = 5.0
                )
            ),
            paidAmount = 5000.0,
            paymentMode = PaymentMode.CASH,
            bankAccountId = "",
            notes = "Updated"
        )

        val repo3 = LocalEncryptedVaultRepository(context)
        assertEquals(15.0, repo3.observeProducts(uid, bizId).first().first().currentStock, 0.01)
        assertEquals(1_760_050_000_000L, repo3.observeInvoices(uid, bizId).first().first().invoiceDateEpoch)
        assertEquals(15000.0, repo3.observeBusinesses(uid).first().first().cashBalance, 0.01)

        // Delete invoice -> stock & cash revert cleanly on disk
        repo3.deleteInvoiceAtomic(uid, bizId, invId)
        val repo4 = LocalEncryptedVaultRepository(context)
        assertTrue(repo4.observeInvoices(uid, bizId).first().isEmpty())
        assertEquals(20.0, repo4.observeProducts(uid, bizId).first().first().currentStock, 0.01)
        assertEquals(10000.0, repo4.observeBusinesses(uid).first().first().cashBalance, 0.01)
    }

    @Test
    fun appLockManager_enforcesPinVerification_backgroundAutoLock_andLockout() {
        var nowMs = 1_000_000L
        val lockMgr = AppLockManager(context, clock = { nowMs })

        assertFalse(lockMgr.state.value.hasPinConfigured)
        lockMgr.setupPin("2580")
        assertTrue(lockMgr.state.value.hasPinConfigured)
        assertTrue(lockMgr.state.value.isUnlocked)

        // Verify encrypted lock file exists in MD Business Manager folder without plaintext PIN
        val lockFile = File(vaultDir, AppLockManager.LOCK_CONFIG_FILENAME)
        assertTrue(lockFile.exists())
        assertFalse(lockFile.readBytes().toString(Charsets.ISO_8859_1).contains("2580"))

        // Auto-lock on backgrounding (e.g. switching to WhatsApp)
        lockMgr.onAppBackgrounded()
        assertFalse(lockMgr.state.value.isUnlocked)

        // 4 wrong attempts -> InvalidPin; 5th -> LockedOut
        repeat(4) { idx ->
            val res = lockMgr.verifyAndUnlock("1111")
            assertEquals(PinVerifyResult.InvalidPin(4 - idx), res)
        }
        val fifth = lockMgr.verifyAndUnlock("9999")
        assertTrue(fifth is PinVerifyResult.LockedOut)

        // Even correct PIN is blocked during cooldown
        val duringCooldown = lockMgr.verifyAndUnlock("2580")
        assertTrue(duringCooldown is PinVerifyResult.LockedOut)

        // Advance clock past 30s cooldown -> correct PIN unlocks
        nowMs += 31_000L
        assertEquals(PinVerifyResult.Success, lockMgr.verifyAndUnlock("2580"))
        assertTrue(lockMgr.state.value.isUnlocked)

        // Change PIN and verify old PIN no longer unlocks
        assertTrue(lockMgr.changePin("2580", "4913").isSuccess)
        lockMgr.lockNow()
        assertFalse(lockMgr.state.value.isUnlocked)
        assertTrue(lockMgr.verifyAndUnlock("2580") is PinVerifyResult.InvalidPin)
        assertEquals(PinVerifyResult.Success, lockMgr.verifyAndUnlock("4913"))
        assertTrue(lockMgr.state.value.isUnlocked)
    }

    @Test
    fun appLockScreen_keypadEntersPinAndUnlocks() {
        var enteredPin: String? = null
        composeRule.setContent {
            MDBusinessManagerTheme {
                AppLockScreen(
                    mode = AppLockMode.UNLOCK,
                    language = AppLanguage.EN,
                    lockState = AppLockUiState(
                        isInitialized = true,
                        hasPinConfigured = true,
                        isLockEnabled = true,
                        isUnlocked = false,
                        allowDeviceUnlock = false
                    ),
                    onVerifyPin = { pin ->
                        enteredPin = pin
                        PinVerifyResult.Success
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("MD Business Manager Locked").assertIsDisplayed()
        composeRule.onNodeWithTag("pin_digit_1").performClick()
        composeRule.onNodeWithTag("pin_digit_2").performClick()
        composeRule.onNodeWithTag("pin_digit_3").performClick()
        composeRule.onNodeWithTag("pin_digit_4").performClick()
        composeRule.onNodeWithTag("pin_submit").performClick()
        composeRule.waitForIdle()

        assertEquals("1234", enteredPin)
    }

    @Test
    fun vaultSecurityScreen_displaysProtectedFolderStatus_andLockNow() {
        var lockedNow = false
        composeRule.setContent {
            MDBusinessManagerTheme {
                VaultSecurityScreen(
                    language = AppLanguage.EN,
                    lockState = AppLockUiState(
                        isInitialized = true,
                        hasPinConfigured = true,
                        isLockEnabled = true,
                        isUnlocked = true,
                        lockOnBackground = true,
                        screenShieldEnabled = true
                    ),
                    vaultStats = VaultStorageStats(
                        folderName = "MD Business Manager",
                        lastSavedEpoch = 1_760_000_000_000L,
                        vaultSizeBytes = 4096L,
                        totalRecordsCount = 24
                    ),
                    onBack = {},
                    onLockNow = { lockedNow = true },
                    onChangePinClick = {},
                    onToggleLockEnabled = {},
                    onToggleLockOnBackground = {},
                    onToggleScreenShield = {},
                    onToggleAllowDeviceUnlock = {},
                    onBackupExport = {},
                    onBackupRestore = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("MD Business Manager").assertIsDisplayed()
        composeRule.onNodeWithText("Disabled (Zero Cloud Upload)").assertIsDisplayed()
        composeRule.onNodeWithText("Private Sandbox • Blocked from other apps").assertIsDisplayed()
        composeRule.onNodeWithTag("security_lock_now_button").performClick()
        composeRule.waitForIdle()
        assertTrue(lockedNow)
    }
}
