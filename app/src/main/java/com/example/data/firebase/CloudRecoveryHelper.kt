package com.example.data.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.local.CloudImportSummary
import com.example.data.local.LocalEncryptedVaultRepository
import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.Expense
import com.example.data.model.Invoice
import com.example.data.model.Party
import com.example.data.model.Product
import com.example.data.model.StockMovement
import com.example.data.model.TransactionRecord
import com.example.data.model.UserProfile
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface CloudRecoveryResult {
    data class Success(val summary: CloudImportSummary) : CloudRecoveryResult
    data object Cancelled : CloudRecoveryResult
    data class Error(val message: String) : CloudRecoveryResult
}

object CloudRecoveryHelper {
    private const val TAG = "CloudRecovery"

    fun currentPreviousAccountEmail(): String? = Firebase.auth.currentUser?.email?.takeIf { it.isNotBlank() }

    private tailrec fun Context?.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    suspend fun recoverIntoLocalVault(
        context: Context,
        vaultRepository: LocalEncryptedVaultRepository,
        targetOwnerUid: String = LocalEncryptedVaultRepository.LOCAL_OWNER_UID,
        forceAccountPicker: Boolean = false
    ): CloudRecoveryResult {
        val appContext = context.applicationContext
        val credentialManager = CredentialManager.create(context)

        try {
            var user = Firebase.auth.currentUser
            if (user == null || forceAccountPicker) {
                val activity = context.findActivity()
                    ?: return CloudRecoveryResult.Error("Unable to open Google Sign-In without an Activity.")
                val clientId = try {
                    appContext.getString(R.string.default_web_client_id)
                } catch (_: Exception) {
                    return CloudRecoveryResult.Error("Google Sign-In configuration missing.")
                }

                if (forceAccountPicker) {
                    withContext(NonCancellable) {
                        try {
                            credentialManager.clearCredentialState(ClearCredentialStateRequest())
                        } catch (_: Exception) {
                        }
                        Firebase.auth.signOut()
                    }
                }

                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()

                val credential = credentialManager.getCredential(activity, request).credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    user = Firebase.auth.currentUser
                } else {
                    return CloudRecoveryResult.Error("Unexpected Google sign-in credential type.")
                }
            }

            val signedInUser = user ?: return CloudRecoveryResult.Error("Google Sign-In did not complete.")
            val uid = signedInUser.uid
            val email = signedInUser.email.orEmpty()

            val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
            val userDoc = db.collection("users").document(uid)

            val profile = try {
                userDoc.get().await().toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, "users/$uid")
                null
            }

            val businesses = try {
                userDoc.collection("businesses").get().await()
                    .toObjects(Business::class.java, ServerTimestampBehavior.ESTIMATE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.LIST, "users/$uid/businesses")
                throw e
            }

            val allBanks = mutableListOf<BankAccount>()
            val allParties = mutableListOf<Party>()
            val allProducts = mutableListOf<Product>()
            val allInvoices = mutableListOf<Invoice>()
            val allTransactions = mutableListOf<TransactionRecord>()
            val allMovements = mutableListOf<StockMovement>()
            val allExpenses = mutableListOf<Expense>()

            for (biz in businesses) {
                val bizDoc = userDoc.collection("businesses").document(biz.id)

                allBanks += fetchSubcollection(bizDoc.collection("bankAccounts"), "users/$uid/businesses/${biz.id}/bankAccounts", BankAccount::class.java)
                allParties += fetchSubcollection(bizDoc.collection("parties"), "users/$uid/businesses/${biz.id}/parties", Party::class.java)
                allProducts += fetchSubcollection(bizDoc.collection("products"), "users/$uid/businesses/${biz.id}/products", Product::class.java)
                allInvoices += fetchSubcollection(bizDoc.collection("invoices"), "users/$uid/businesses/${biz.id}/invoices", Invoice::class.java)
                allTransactions += fetchSubcollection(bizDoc.collection("transactions"), "users/$uid/businesses/${biz.id}/transactions", TransactionRecord::class.java)
                allMovements += fetchSubcollection(bizDoc.collection("stockMovements"), "users/$uid/businesses/${biz.id}/stockMovements", StockMovement::class.java)
                allExpenses += fetchSubcollection(bizDoc.collection("expenses"), "users/$uid/businesses/${biz.id}/expenses", Expense::class.java)
            }

            val summary = vaultRepository.importCloudSnapshot(
                targetOwnerUid = targetOwnerUid,
                sourceEmail = email,
                importedProfile = profile,
                businesses = businesses,
                bankAccounts = allBanks,
                parties = allParties,
                products = allProducts,
                invoices = allInvoices,
                transactions = allTransactions,
                stockMovements = allMovements,
                expenses = allExpenses
            )

            // Disconnect Firebase Auth cleanly once data is safely locked inside mobile folder
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state after recovery: ${e.message}")
                } finally {
                    Firebase.auth.signOut()
                }
            }

            return CloudRecoveryResult.Success(summary)
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled during recovery: ${e.message}", e)
            return CloudRecoveryResult.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloud recovery failed", e)
            return CloudRecoveryResult.Error(e.localizedMessage ?: "Failed to fetch previous cloud data.")
        }
    }

    private suspend fun <T : Any> fetchSubcollection(
        query: com.google.firebase.firestore.CollectionReference,
        path: String,
        clazz: Class<T>
    ): List<T> {
        return try {
            query.get().await().toObjects(clazz, ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }
}
