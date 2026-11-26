package com.example.ui.parties

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.contacts.ContactDeduplicator
import com.example.data.contacts.PhoneContactItem
import com.example.data.contacts.PhoneContactsLoader
import com.example.data.contacts.PhoneNumberOption
import com.example.data.model.AppLanguage
import com.example.data.model.BankAccount
import com.example.data.model.Invoice
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.TransactionRecord
import com.example.ui.i18n.stringsFor
import com.example.ui.theme.MdCoolMistBg
import com.example.ui.theme.MdCrimson
import com.example.ui.theme.MdCyan
import com.example.ui.theme.MdDeepHeroNavy
import com.example.ui.theme.MdEmerald
import com.example.ui.theme.MdEmeraldBg
import com.example.ui.theme.MdIceContainer
import com.example.ui.theme.MdIndigo
import com.example.ui.theme.MdNavy
import com.example.ui.theme.MdRoyalBlue
import com.example.ui.theme.MdTextSecondary
import com.example.ui.theme.MdTileBorder
import com.example.ui.theme.MdViolet
import com.example.utils.FormatUtils
import kotlinx.coroutines.launch

private enum class PartyCategoryFilter { ALL, CUSTOMERS, SUPPLIERS }
private enum class PartyBalanceFilter { ALL, TO_PAY, TO_COLLECT }
private enum class PartySortMode { DEFAULT, NAME_ASC, HIGHEST_BALANCE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartiesScreen(
    language: AppLanguage,
    customers: List<Party>,
    suppliers: List<Party>,
    invoices: List<Invoice>,
    transactions: List<TransactionRecord>,
    bankAccounts: List<BankAccount>,
    initialTab: Int = 0,
    onSaveParty: (Party) -> Unit,
    onDeleteParty: (Party) -> Unit,
    onRecordSettlement: (isReceiptFromCustomer: Boolean, partyId: String, amount: Double, mode: PaymentMode, bankId: String, note: String) -> Unit,
    onImportPhoneContact: ((partyType: PartyType, name: String, mobile: String) -> Unit)? = null,
    onShowMessage: (String) -> Unit = {},
    hasContactsPermission: (Context) -> Boolean = { PhoneContactsLoader.hasReadContactsPermission(it) },
    contactLoader: suspend (Context) -> List<PhoneContactItem> = { PhoneContactsLoader.loadAllContacts(it) }
) {
    val context = LocalContext.current
    val strings = stringsFor(language)
    val isHindi = language == AppLanguage.HI

    var categoryFilter by remember(initialTab) {
        mutableStateOf(if (initialTab == 1) PartyCategoryFilter.SUPPLIERS else PartyCategoryFilter.ALL)
    }
    var balanceFilter by remember { mutableStateOf(PartyBalanceFilter.ALL) }
    var sortMode by remember { mutableStateOf(PartySortMode.DEFAULT) }
    var nonZeroOnly by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showFilterByMenu by remember { mutableStateOf(false) }
    var bannerDismissed by remember { mutableStateOf(false) }
    var showSharedLedgersDialog by remember { mutableStateOf(false) }
    var showFabAddMenu by remember { mutableStateOf(false) }
    var createPartyTypeDialog by remember { mutableStateOf<PartyType?>(null) }

    var editingParty by remember { mutableStateOf<Party?>(null) }
    var selectedParty by remember { mutableStateOf<Party?>(null) }
    var settleTarget by remember { mutableStateOf<Party?>(null) }

    var contactPickerTarget by remember { mutableStateOf<PartyType?>(null) }
    var formContactCallback by remember { mutableStateOf<((String, String) -> Unit)?>(null) }
    var formContactPickerType by remember { mutableStateOf(PartyType.CUSTOMER) }
    var permissionDeniedAttempted by remember { mutableStateOf(false) }
    var contactsReloadTrigger by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedAttempted = false
            contactsReloadTrigger++
        } else {
            permissionDeniedAttempted = true
        }
    }

    fun launchContactPicker(targetType: PartyType) {
        contactPickerTarget = targetType
        if (hasContactsPermission(context)) {
            permissionDeniedAttempted = false
            contactsReloadTrigger++
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    fun launchFormContactPicker(targetType: PartyType, onPicked: (String, String) -> Unit) {
        formContactPickerType = targetType
        formContactCallback = onPicked
        if (hasContactsPermission(context)) {
            permissionDeniedAttempted = false
            contactsReloadTrigger++
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    @Composable
    fun RenderFormContactPickerDialogIfOpen() {
        formContactCallback?.let { onPicked ->
            Dialog(
                onDismissRequest = { formContactCallback = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                PhoneContactPickerScreen(
                    language = language,
                    targetType = formContactPickerType,
                    existingInCategory = if (formContactPickerType == PartyType.CUSTOMER) customers else suppliers,
                    isFormSelectionMode = true,
                    permissionDeniedAttempted = permissionDeniedAttempted,
                    reloadTrigger = contactsReloadTrigger,
                    hasContactsPermission = hasContactsPermission,
                    contactLoader = contactLoader,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                    onOpenAppSettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    },
                    onNotifyMessage = onShowMessage,
                    onSelectContactNumber = { contactName, selectedNumber ->
                        onPicked(contactName.trim(), selectedNumber.trim())
                        formContactCallback = null
                    },
                    onBack = { formContactCallback = null }
                )
            }
        }
    }

    selectedParty?.let { detailParty ->
        val fresh = (customers + suppliers).firstOrNull { it.id == detailParty.id } ?: detailParty
        PartyDetailView(
            party = fresh,
            invoices = invoices.filter { it.partyId == fresh.id },
            transactions = transactions.filter { it.partyId == fresh.id },
            onBack = { selectedParty = null },
            onEdit = { editingParty = fresh },
            onDelete = {
                onDeleteParty(fresh)
                selectedParty = null
            },
            onSettle = { settleTarget = fresh }
        )
        editingParty?.let { party ->
            val editType = PartyType.fromValue(party.partyType)
            PartyFormDialog(
                partyType = editType,
                initial = party,
                onPickFromContacts = { callback -> launchFormContactPicker(editType, callback) },
                onDismiss = { editingParty = null },
                onSave = { updated ->
                    onSaveParty(updated)
                    editingParty = null
                }
            )
        }
        settleTarget?.let { p ->
            PartySettlementDialog(
                party = p,
                bankAccounts = bankAccounts,
                onDismiss = { settleTarget = null },
                onSubmit = { amt, mode, bankId, note ->
                    onRecordSettlement(p.partyType == PartyType.CUSTOMER.value, p.id, amt, mode, bankId, note)
                    settleTarget = null
                }
            )
        }
        RenderFormContactPickerDialogIfOpen()
        return
    }

    contactPickerTarget?.let { pickerType ->
        val existingInCategory = if (pickerType == PartyType.CUSTOMER) customers else suppliers
        PhoneContactPickerScreen(
            language = language,
            targetType = pickerType,
            existingInCategory = existingInCategory,
            onChangeTargetType = { contactPickerTarget = it },
            permissionDeniedAttempted = permissionDeniedAttempted,
            reloadTrigger = contactsReloadTrigger,
            hasContactsPermission = hasContactsPermission,
            contactLoader = contactLoader,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
            onOpenAppSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            },
            onNotifyMessage = onShowMessage,
            onSelectContactNumber = { contactName, selectedNumber ->
                val duplicate = ContactDeduplicator.findExistingDuplicate(
                    existingParties = existingInCategory,
                    targetType = pickerType,
                    contactName = contactName,
                    selectedNumber = selectedNumber
                )
                val catLabel = if (pickerType == PartyType.CUSTOMER) "Customer" else "Supplier"
                if (duplicate != null) {
                    val phoneText = duplicate.mobile.ifBlank { selectedNumber }
                    onShowMessage("${duplicate.name} ($phoneText) is already saved in $catLabel")
                } else {
                    if (onImportPhoneContact != null) {
                        onImportPhoneContact(pickerType, contactName, selectedNumber)
                    } else {
                        onSaveParty(
                            Party(
                                partyType = pickerType.value,
                                name = contactName.trim(),
                                mobile = selectedNumber.trim()
                            )
                        )
                    }
                    contactPickerTarget = null
                }
            },
            onBack = { contactPickerTarget = null }
        )
        return
    }

    val activeContactType = if (categoryFilter == PartyCategoryFilter.SUPPLIERS) {
        PartyType.SUPPLIER
    } else {
        PartyType.CUSTOMER
    }
    val allCombined = remember(customers, suppliers) { customers + suppliers }
    val baseSource = remember(customers, suppliers, categoryFilter) {
        when (categoryFilter) {
            PartyCategoryFilter.ALL -> customers + suppliers
            PartyCategoryFilter.CUSTOMERS -> customers
            PartyCategoryFilter.SUPPLIERS -> suppliers
        }
    }
    val filtered = remember(baseSource, search, balanceFilter, nonZeroOnly, sortMode) {
        val q = search.trim().lowercase()
        val list = baseSource.filter { p ->
            val qOk = q.isEmpty() || p.name.lowercase().contains(q) ||
                p.mobile.contains(q) || p.businessName.lowercase().contains(q)
            val bOk = when (balanceFilter) {
                PartyBalanceFilter.ALL -> true
                PartyBalanceFilter.TO_PAY -> p.partyType == PartyType.SUPPLIER.value && p.currentBalance > 0.0
                PartyBalanceFilter.TO_COLLECT -> p.partyType == PartyType.CUSTOMER.value && p.currentBalance > 0.0
            }
            val nzOk = !nonZeroOnly || p.currentBalance > 0.0
            qOk && bOk && nzOk
        }
        when (sortMode) {
            PartySortMode.DEFAULT -> list
            PartySortMode.NAME_ASC -> list.sortedBy { it.name.lowercase() }
            PartySortMode.HIGHEST_BALANCE -> list.sortedByDescending { it.currentBalance }
        }
    }

    BackHandler(enabled = showFabAddMenu) {
        showFabAddMenu = false
    }

    Scaffold(
        containerColor = Color.White,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(
                    visible = showFabAddMenu,
                    enter = fadeIn(tween(150)) + expandVertically(
                        expandFrom = Alignment.Bottom,
                        animationSpec = tween(180)
                    ),
                    exit = fadeOut(tween(120)) + shrinkVertically(
                        shrinkTowards = Alignment.Bottom,
                        animationSpec = tween(150)
                    )
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.testTag("fab_party_type_menu")
                    ) {
                        Surface(
                            onClick = {
                                showFabAddMenu = false
                                launchContactPicker(activeContactType)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 6.dp,
                            tonalElevation = 2.dp,
                            border = BorderStroke(1.dp, Color(0xFF5345E6).copy(alpha = 0.25f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("fab_pick_phone_contact_option")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF5345E6).copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Contacts,
                                        contentDescription = null,
                                        tint = Color(0xFF5345E6),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (isHindi) "फ़ोन कॉन्टैक्ट से चुनें" else "From Phone Contacts",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = Color(0xFF1F2437)
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                showFabAddMenu = false
                                createPartyTypeDialog = PartyType.CUSTOMER
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 6.dp,
                            tonalElevation = 2.dp,
                            border = BorderStroke(1.dp, MdRoyalBlue.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("fab_add_customer_option")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(MdRoyalBlue.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PersonAdd,
                                        contentDescription = null,
                                        tint = MdRoyalBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (isHindi) "ग्राहक जोड़ें (Customer)" else "Add Customer",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = Color(0xFF1F2437)
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                showFabAddMenu = false
                                createPartyTypeDialog = PartyType.SUPPLIER
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 6.dp,
                            tonalElevation = 2.dp,
                            border = BorderStroke(1.dp, Color(0xFF0D9488).copy(alpha = 0.28f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("fab_add_supplier_option")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0D9488).copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Store,
                                        contentDescription = null,
                                        tint = Color(0xFF0D9488),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (isHindi) "सप्लायर जोड़ें (Supplier)" else "Add Supplier",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = Color(0xFF1F2437)
                                )
                            }
                        }
                    }
                }

                ExtendedFloatingActionButton(
                    onClick = { showFabAddMenu = !showFabAddMenu },
                    containerColor = if (showFabAddMenu) Color(0xFF2B3042) else MdRoyalBlue,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("manual_add_party_fab")
                ) {
                    Icon(
                        imageVector = if (showFabAddMenu) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = if (showFabAddMenu) "Close add menu" else "Add Customer or Supplier"
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (showFabAddMenu) {
                            if (isHindi) "बंद करें" else "Close"
                        } else {
                            if (isHindi) "नई पार्टी" else "Add Party"
                        }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
            ) {
            // White Header matching photo: "Parties" + Search icon + Contacts import icon
            Surface(color = Color.White, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.navParties,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1F2437)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) search = ""
                                },
                                modifier = Modifier.testTag("parties_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search Parties",
                                    tint = Color(0xFF5345E6),
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                            IconButton(
                                onClick = { launchContactPicker(activeContactType) },
                                modifier = Modifier.testTag("add_party_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = "Pick from Phone Contacts",
                                    tint = Color(0xFF5345E6),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    if (showSearchBar) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text(if (isHindi) "नाम या मोबाइल खोजें..." else "Search party name or mobile...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (search.isNotEmpty()) {
                                    IconButton(onClick = { search = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .testTag("parties_search_input")
                        )
                    }

                    // Filter Pills Row matching photo: To Pay | To Collect | Category v | Filter By =
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PartyPillChip(
                            label = if (isHindi) "देना बाकी" else "To Pay",
                            selected = balanceFilter == PartyBalanceFilter.TO_PAY,
                            testTag = "chip_to_pay",
                            onClick = {
                                balanceFilter = if (balanceFilter == PartyBalanceFilter.TO_PAY) {
                                    PartyBalanceFilter.ALL
                                } else {
                                    PartyBalanceFilter.TO_PAY
                                }
                            }
                        )
                        PartyPillChip(
                            label = if (isHindi) "लेना बाकी" else "To Collect",
                            selected = balanceFilter == PartyBalanceFilter.TO_COLLECT,
                            testTag = "chip_to_collect",
                            onClick = {
                                balanceFilter = if (balanceFilter == PartyBalanceFilter.TO_COLLECT) {
                                    PartyBalanceFilter.ALL
                                } else {
                                    PartyBalanceFilter.TO_COLLECT
                                }
                            }
                        )
                        Box {
                            val catLabel = when (categoryFilter) {
                                PartyCategoryFilter.ALL -> if (isHindi) "श्रेणी" else "Category"
                                PartyCategoryFilter.CUSTOMERS -> if (isHindi) "ग्राहक" else "Customers"
                                PartyCategoryFilter.SUPPLIERS -> if (isHindi) "सप्लायर" else "Suppliers"
                            }
                            PartyPillChip(
                                label = catLabel,
                                selected = categoryFilter != PartyCategoryFilter.ALL,
                                trailingIcon = Icons.Default.KeyboardArrowDown,
                                testTag = "chip_category",
                                onClick = { showCategoryMenu = true }
                            )
                            DropdownMenu(
                                expanded = showCategoryMenu,
                                onDismissRequest = { showCategoryMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isHindi) "सभी पार्टियां (${allCombined.size})" else "All Parties (${allCombined.size})") },
                                    trailingIcon = if (categoryFilter == PartyCategoryFilter.ALL) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = MdRoyalBlue) }
                                    } else null,
                                    modifier = Modifier.testTag("category_all"),
                                    onClick = {
                                        categoryFilter = PartyCategoryFilter.ALL
                                        showCategoryMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("${strings.customersTab} (${customers.size})") },
                                    trailingIcon = if (categoryFilter == PartyCategoryFilter.CUSTOMERS) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = MdRoyalBlue) }
                                    } else null,
                                    modifier = Modifier.testTag("tab_customers"),
                                    onClick = {
                                        categoryFilter = PartyCategoryFilter.CUSTOMERS
                                        showCategoryMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("${strings.suppliersTab} (${suppliers.size})") },
                                    trailingIcon = if (categoryFilter == PartyCategoryFilter.SUPPLIERS) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = MdRoyalBlue) }
                                    } else null,
                                    modifier = Modifier.testTag("tab_suppliers"),
                                    onClick = {
                                        categoryFilter = PartyCategoryFilter.SUPPLIERS
                                        showCategoryMenu = false
                                    }
                                )
                            }
                        }

                        Box {
                            PartyPillChip(
                                label = if (isHindi) "फ़िल्टर" else "Filter By",
                                selected = nonZeroOnly || sortMode != PartySortMode.DEFAULT,
                                trailingIcon = Icons.Default.FilterList,
                                trailingTint = Color(0xFF5345E6),
                                testTag = "chip_filter_by",
                                onClick = { showFilterByMenu = true }
                            )
                            DropdownMenu(
                                expanded = showFilterByMenu,
                                onDismissRequest = { showFilterByMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Sort: Name (A–Z)") },
                                    trailingIcon = if (sortMode == PartySortMode.NAME_ASC) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = MdRoyalBlue) }
                                    } else null,
                                    onClick = {
                                        sortMode = PartySortMode.NAME_ASC
                                        showFilterByMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Sort: Highest Balance") },
                                    trailingIcon = if (sortMode == PartySortMode.HIGHEST_BALANCE) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = MdRoyalBlue) }
                                    } else null,
                                    onClick = {
                                        sortMode = PartySortMode.HIGHEST_BALANCE
                                        showFilterByMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (nonZeroOnly) "Show All Balances" else "Non-Zero Balances Only") },
                                    trailingIcon = if (nonZeroOnly) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = MdRoyalBlue) }
                                    } else null,
                                    onClick = {
                                        nonZeroOnly = !nonZeroOnly
                                        showFilterByMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Reset Filters") },
                                    onClick = {
                                        categoryFilter = PartyCategoryFilter.ALL
                                        balanceFilter = PartyBalanceFilter.ALL
                                        sortMode = PartySortMode.DEFAULT
                                        nonZeroOnly = false
                                        showFilterByMenu = false
                                    }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = Color(0xFFEDEEF4), thickness = 1.dp)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!bannerDismissed) {
                    item(key = "shared_ledgers_banner") {
                        SharedLedgersBanner(
                            isHindi = isHindi,
                            onViewSharedLedgers = { showSharedLedgersDialog = true },
                            onDismiss = { bannerDismissed = true }
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_parties_card") {
                        ElevatedCard(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(MdIceContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Contacts,
                                        contentDescription = null,
                                        tint = MdRoyalBlue,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Text(
                                    text = if (baseSource.isEmpty()) {
                                        if (categoryFilter == PartyCategoryFilter.SUPPLIERS) "No Suppliers added yet"
                                        else "No Parties added yet"
                                    } else {
                                        "No matching parties found"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Pick directly from your mobile contacts or tap Add Party to start tracking customer & supplier ledgers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MdTextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { launchContactPicker(activeContactType) },
                                        modifier = Modifier.testTag("empty_import_contact_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = MdRoyalBlue)
                                    ) {
                                        Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("From Contacts")
                                    }
                                    OutlinedButton(onClick = { createPartyTypeDialog = activeContactType }) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add Party")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { party ->
                        PartyPhotoRowCard(
                            party = party,
                            isHindi = isHindi,
                            onClick = { selectedParty = party }
                        )
                    }
                }
            }
        }

            if (showFabAddMenu) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.22f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showFabAddMenu = false }
                )
            }
        }
    }

    if (showSharedLedgersDialog) {
        SharedLedgersDialog(
            parties = allCombined,
            invoices = invoices,
            onDismiss = { showSharedLedgersDialog = false },
            onSelectParty = { party ->
                showSharedLedgersDialog = false
                selectedParty = party
            },
            onShareLedger = { party ->
                val isCust = party.partyType == PartyType.CUSTOMER.value
                val statusLabel = if (isCust) "To Collect" else "To Pay"
                val shareBody = buildString {
                    appendLine("Party Ledger Summary - ${party.name}")
                    appendLine("Type: ${if (isCust) "Customer" else "Supplier"}")
                    if (party.mobile.isNotBlank()) appendLine("Mobile: ${party.mobile}")
                    appendLine("Balance ($statusLabel): ${FormatUtils.formatInr(party.currentBalance)}")
                    appendLine("Total Billed: ${FormatUtils.formatInr(party.totalVolume)}")
                    appendLine("Total Settled: ${FormatUtils.formatInr(party.totalSettled)}")
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Ledger - ${party.name}")
                    putExtra(Intent.EXTRA_TEXT, shareBody)
                }
                context.startActivity(Intent.createChooser(intent, "Share Party Ledger"))
            }
        )
    }

    createPartyTypeDialog?.let { defaultType ->
        var chosenType by remember(defaultType) { mutableStateOf(defaultType) }
        PartyFormDialog(
            partyType = chosenType,
            initial = null,
            allowTypeSwitch = true,
            onChangeType = { chosenType = it },
            onPickFromContacts = { callback -> launchFormContactPicker(chosenType, callback) },
            onDismiss = { createPartyTypeDialog = null },
            onSave = { newParty ->
                onSaveParty(newParty)
                createPartyTypeDialog = null
            }
        )
    }

    RenderFormContactPickerDialogIfOpen()
}

@Composable
private fun PartyPillChip(
    label: String,
    selected: Boolean,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailingTint: Color? = null,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) Color(0xFF5345E6).copy(alpha = 0.12f) else Color(0xFFF3F4F8),
        border = if (selected) BorderStroke(1.dp, Color(0xFF5345E6)) else null,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Color(0xFF5345E6) else Color(0xFF2B3042),
                maxLines = 1
            )
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = trailingTint ?: if (selected) Color(0xFF5345E6) else Color(0xFF3E4456),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun SharedLedgersBanner(
    isHindi: Boolean,
    onViewSharedLedgers: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .testTag("shared_ledgers_banner")
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF39342C),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, end = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFF3E3931), Color(0xFF28251F))
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isHindi) "पार्टी का लेजर पूछने से परेशान हैं?" else "Tired of asking Party’s Ledger",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2
                    )
                    Surface(
                        onClick = onViewSharedLedgers,
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFCF3CE),
                        modifier = Modifier.testTag("view_shared_ledgers_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isHindi) "शेयर्ड लेजर देखें" else "View SharedLedgers",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1F2437)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color(0xFF1F2437),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))
                LedgerNotepadPencilGraphic(modifier = Modifier.size(width = 76.dp, height = 62.dp))
            }
        }

        // Top-right circular X dismiss button overlapping corner like in photo
        Surface(
            onClick = onDismiss,
            shape = CircleShape,
            color = Color(0xFFB4B8C4),
            modifier = Modifier
                .size(22.dp)
                .align(Alignment.TopEnd)
                .testTag("dismiss_shared_ledgers_banner")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss banner",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun LedgerNotepadPencilGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Notepad blue back cover
        drawRoundRect(
            color = Color(0xFF2563EB),
            topLeft = Offset(w * 0.14f, h * 0.10f),
            size = Size(w * 0.56f, h * 0.84f),
            cornerRadius = CornerRadius(10f, 10f)
        )
        // Notepad white paper front
        drawRoundRect(
            color = Color(0xFFF8FAFC),
            topLeft = Offset(w * 0.19f, h * 0.08f),
            size = Size(w * 0.54f, h * 0.80f),
            cornerRadius = CornerRadius(8f, 8f)
        )
        // Spiral rings along left edge of paper
        for (i in 0..4) {
            val ry = h * (0.18f + i * 0.14f)
            drawCircle(
                color = Color(0xFF475569),
                radius = 3.2f,
                center = Offset(w * 0.19f, ry)
            )
            drawLine(
                color = Color(0xFF94A3B8),
                start = Offset(w * 0.09f, ry),
                end = Offset(w * 0.21f, ry),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
        // Horizontal ruled lines on paper
        for (i in 0..3) {
            val ly = h * (0.26f + i * 0.15f)
            drawLine(
                color = Color(0xFFCBD5E1),
                start = Offset(w * 0.29f, ly),
                end = Offset(w * 0.63f, ly),
                strokeWidth = 3.2f,
                cap = StrokeCap.Round
            )
        }

        // Tilted Yellow/Orange Pencil
        rotate(degrees = 36f, pivot = Offset(w * 0.66f, h * 0.45f)) {
            val px = w * 0.58f
            val py = h * 0.12f
            val pw = w * 0.13f
            val ph = h * 0.60f

            // Red eraser cap
            drawRoundRect(
                color = Color(0xFFEF4444),
                topLeft = Offset(px, py - h * 0.08f),
                size = Size(pw, h * 0.10f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            // Silver ferrule
            drawRect(
                color = Color(0xFFE2E8F0),
                topLeft = Offset(px, py),
                size = Size(pw, h * 0.07f)
            )
            // Amber pencil body
            drawRect(
                color = Color(0xFFF59E0B),
                topLeft = Offset(px, py + h * 0.07f),
                size = Size(pw, ph)
            )
            // Wood cone + lead tip
            val tipPath = Path().apply {
                moveTo(px, py + h * 0.07f + ph)
                lineTo(px + pw, py + h * 0.07f + ph)
                lineTo(px + pw / 2f, py + h * 0.07f + ph + h * 0.16f)
                close()
            }
            drawPath(tipPath, color = Color(0xFFFDE68A))
            val leadPath = Path().apply {
                moveTo(px + pw * 0.30f, py + h * 0.07f + ph + h * 0.10f)
                lineTo(px + pw * 0.70f, py + h * 0.07f + ph + h * 0.10f)
                lineTo(px + pw / 2f, py + h * 0.07f + ph + h * 0.16f)
                close()
            }
            drawPath(leadPath, color = Color(0xFF1E293B))
        }
    }
}

@Composable
private fun PartyPhotoRowCard(
    party: Party,
    isHindi: Boolean,
    onClick: () -> Unit
) {
    val isSupplier = party.partyType == PartyType.SUPPLIER.value
    val initialChar = party.name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "P"
    val avatarColors = remember {
        listOf(
            Color(0xFFF3E7F3) to Color(0xFF374151),
            Color(0xFFEBECF8) to Color(0xFF334155),
            Color(0xFFE8F4EE) to Color(0xFF1E3A2F),
            Color(0xFFFFF3E0) to Color(0xFF4A3420)
        )
    }
    val (badgeBg, badgeFg) = avatarColors[(party.name.hashCode() and 0x7fffffff) % avatarColors.size]
    val roleLabel = when {
        isSupplier && isHindi -> "सप्लायर"
        isSupplier -> "Supplier"
        isHindi -> "ग्राहक"
        else -> "Customer"
    }
    val subtitleText = if (party.mobile.isNotBlank()) "$roleLabel • ${party.mobile}" else roleLabel

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(0.8.dp, Color(0xFFECEEF4)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("party_card_${party.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initialChar,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = party.name,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1F2437),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleText,
                    fontSize = 13.sp,
                    color = Color(0xFF7B8197),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = FormatUtils.formatInr(party.currentBalance),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        party.currentBalance <= 0.0 -> Color(0xFF1F2437)
                        isSupplier -> MdCrimson
                        else -> MdEmerald
                    }
                )
                if (party.currentBalance > 0.0) {
                    Text(
                        text = if (isSupplier) "To Pay" else "To Collect",
                        fontSize = 10.5.sp,
                        color = if (isSupplier) MdCrimson else MdEmerald,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedLedgersDialog(
    parties: List<Party>,
    invoices: List<Invoice>,
    onDismiss: () -> Unit,
    onSelectParty: (Party) -> Unit,
    onShareLedger: (Party) -> Unit
) {
    val totalCollect = parties.filter { it.partyType == PartyType.CUSTOMER.value }.sumOf { it.currentBalance }
    val totalPay = parties.filter { it.partyType == PartyType.SUPPLIER.value }.sumOf { it.currentBalance }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shared Party Ledgers", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = MdEmeraldBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text("To Collect", fontSize = 11.sp, color = MdEmerald)
                            Text(FormatUtils.formatInr(totalCollect), fontWeight = FontWeight.Bold, color = MdEmerald)
                        }
                    }
                    Surface(
                        color = Color(0xFFFDECEC),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text("To Pay", fontSize = 11.sp, color = MdCrimson)
                            Text(FormatUtils.formatInr(totalPay), fontWeight = FontWeight.Bold, color = MdCrimson)
                        }
                    }
                }

                if (parties.isEmpty()) {
                    Text("No party ledgers yet. Add a Customer or Supplier to view and share balances.", color = MdTextSecondary)
                } else {
                    parties.forEach { party ->
                        val invCount = invoices.count { it.partyId == party.id }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFE8EAF2)),
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth().clickable { onSelectParty(party) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(party.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${if (party.partyType == PartyType.SUPPLIER.value) "Supplier" else "Customer"} • $invCount bills",
                                        fontSize = 11.5.sp,
                                        color = MdTextSecondary
                                    )
                                }
                                Text(
                                    text = FormatUtils.formatInr(party.currentBalance),
                                    fontWeight = FontWeight.Bold,
                                    color = if (party.partyType == PartyType.SUPPLIER.value && party.currentBalance > 0) MdCrimson else MdEmerald
                                )
                                IconButton(onClick = { onShareLedger(party) }) {
                                    Icon(Icons.Default.Share, contentDescription = "Share ${party.name} ledger", tint = MdRoyalBlue)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun PhoneContactPickerScreen(
    language: AppLanguage,
    targetType: PartyType,
    existingInCategory: List<Party>,
    isFormSelectionMode: Boolean = false,
    onChangeTargetType: ((PartyType) -> Unit)? = null,
    permissionDeniedAttempted: Boolean,
    reloadTrigger: Int,
    hasContactsPermission: (Context) -> Boolean,
    contactLoader: suspend (Context) -> List<PhoneContactItem>,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onNotifyMessage: (String) -> Unit,
    onSelectContactNumber: (contactName: String, selectedNumber: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var permissionGranted by remember { mutableStateOf(hasContactsPermission(context)) }
    var isLoading by remember { mutableStateOf(permissionGranted) }
    var contacts by remember { mutableStateOf<List<PhoneContactItem>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var multiNumberContact by remember { mutableStateOf<PhoneContactItem?>(null) }
    var manualRefreshCount by remember { mutableIntStateOf(0) }

    fun reloadContacts() {
        val grantedNow = hasContactsPermission(context)
        permissionGranted = grantedNow
        if (!grantedNow) {
            isLoading = false
            contacts = emptyList()
            return
        }
        scope.launch {
            isLoading = true
            loadError = null
            try {
                contacts = contactLoader(context)
            } catch (e: Exception) {
                loadError = e.localizedMessage ?: "Unable to read phone contacts"
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(reloadTrigger, manualRefreshCount) {
        reloadContacts()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val grantedOnResume = hasContactsPermission(context)
                if (grantedOnResume && (!permissionGranted || contacts.isEmpty())) {
                    reloadContacts()
                } else {
                    permissionGranted = grantedOnResume
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isHindi = language == AppLanguage.HI
    val isCustomer = targetType == PartyType.CUSTOMER
    val headerTitle = when {
        isCustomer && isHindi -> "फ़ोन से ग्राहक चुनें"
        !isCustomer && isHindi -> "फ़ोन से सप्लायर चुनें"
        isCustomer -> "Select Customer Contact"
        else -> "Select Supplier Contact"
    }
    val categoryLabel = if (isCustomer) "Customer" else "Supplier"

    val filteredContacts = remember(contacts, query) {
        val q = query.trim().lowercase()
        val qDigits = q.filter { it.isDigit() }
        if (q.isEmpty()) {
            contacts
        } else {
            contacts.filter { item ->
                item.displayName.lowercase().contains(q) ||
                    item.numbers.any { option ->
                        option.number.lowercase().contains(q) ||
                            (qDigits.isNotEmpty() && (
                                option.normalizedDigits.contains(qDigits) ||
                                    option.number.filter { it.isDigit() }.contains(qDigits)
                                ))
                    }
            }
        }
    }

    val avatarPalette = remember {
        listOf(MdRoyalBlue, MdViolet, MdEmerald, MdCyan, MdIndigo, MdNavy)
    }

    Scaffold(
        containerColor = MdCoolMistBg,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(MdDeepHeroNavy, MdRoyalBlue)
                        )
                    )
                    .statusBarsPadding()
                    .padding(top = 8.dp, bottom = 14.dp, start = 8.dp, end = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("contact_picker_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                !permissionGranted -> "Allow contact permission to load all contacts"
                                isLoading -> "Loading mobile contacts..."
                                isFormSelectionMode -> "${contacts.size} phone contacts • Tap a contact to fill number"
                                else -> "${contacts.size} phone contacts • Tap to save as $categoryLabel"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (permissionGranted) {
                        IconButton(
                            onClick = { manualRefreshCount++ },
                            modifier = Modifier.testTag("contact_picker_refresh")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh contacts",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (!permissionGranted) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ElevatedCard(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MdIceContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = null,
                                    tint = MdRoyalBlue,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = "Contacts Permission Required",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (permissionDeniedAttempted) {
                                    "Permission was denied. Grant Contacts access below or open App Settings so you can pick $categoryLabel directly from your mobile phonebook."
                                } else {
                                    "Allow access to your mobile phonebook to browse, search, and save $categoryLabel contacts in one tap."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MdTextSecondary
                            )
                            Button(
                                onClick = onRequestPermission,
                                modifier = Modifier.fillMaxWidth().testTag("grant_contacts_permission_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = MdRoyalBlue)
                            ) {
                                Text("Allow Contacts Access")
                            }
                            OutlinedButton(
                                onClick = onOpenAppSettings,
                                modifier = Modifier.fillMaxWidth().testTag("open_contact_settings_button")
                            ) {
                                Text("Open App Settings")
                            }
                        }
                    }
                }
            } else {
                if (onChangeTargetType != null && !isFormSelectionMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = targetType == PartyType.CUSTOMER,
                            onClick = { onChangeTargetType(PartyType.CUSTOMER) },
                            label = { Text(if (isHindi) "ग्राहक (Customer)" else "Save as Customer") },
                            modifier = Modifier.testTag("picker_type_customer")
                        )
                        FilterChip(
                            selected = targetType == PartyType.SUPPLIER,
                            onClick = { onChangeTargetType(PartyType.SUPPLIER) },
                            label = { Text(if (isHindi) "सप्लायर (Supplier)" else "Save as Supplier") },
                            modifier = Modifier.testTag("picker_type_supplier")
                        )
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search contact name or mobile number...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MdRoyalBlue) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = MdRoyalBlue,
                        unfocusedBorderColor = MdTileBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("contact_picker_search")
                )

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = MdRoyalBlue)
                                Text(
                                    text = "Loading all phone contacts...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MdTextSecondary
                                )
                            }
                        }
                    }
                    loadError != null -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(loadError ?: "Unable to load contacts", color = MdCrimson)
                                Button(onClick = { manualRefreshCount++ }) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                    filteredContacts.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = null,
                                    tint = MdTextSecondary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = if (contacts.isEmpty()) "No mobile contacts with phone numbers found on device"
                                    else "No contacts match \"$query\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MdTextSecondary
                                )
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().testTag("contact_picker_list"),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredContacts, key = { it.contactId }) { contact ->
                                val alreadySaved = ContactDeduplicator.isContactSavedInCategory(
                                    existingParties = existingInCategory,
                                    targetType = targetType,
                                    contact = contact
                                )
                                val initialChar = contact.displayName
                                    .firstOrNull { it.isLetterOrDigit() }
                                    ?.uppercaseChar()
                                    ?: '#'
                                val avatarColor = avatarPalette[(contact.contactId.hashCode() and 0x7fffffff) % avatarPalette.size]
                                val primaryNumber = contact.numbers.first()

                                Surface(
                                    onClick = {
                                        if (contact.numbers.size == 1) {
                                            val chosen = contact.numbers.first().number
                                            onSelectContactNumber(contact.displayName, chosen)
                                        } else {
                                            multiNumberContact = contact
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White,
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (alreadySaved) MdEmerald.copy(alpha = 0.45f) else MdTileBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("phone_contact_item_${contact.contactId}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(avatarColor.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = initialChar.toString(),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = avatarColor
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = contact.displayName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (alreadySaved) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MdEmeraldBg
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.CheckCircle,
                                                                contentDescription = null,
                                                                tint = MdEmerald,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                            Text(
                                                                text = "Saved",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MdEmerald
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Phone,
                                                    contentDescription = null,
                                                    tint = MdTextSecondary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = "${primaryNumber.number} (${primaryNumber.typeLabel})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MdTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (contact.numbers.size > 1) {
                                                Spacer(Modifier.height(4.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MdIceContainer
                                                ) {
                                                    Text(
                                                        text = "+${contact.numbers.size - 1} more numbers • Tap to choose",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MdRoyalBlue,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    multiNumberContact?.let { contact ->
        MultiNumberChoiceDialog(
            contact = contact,
            targetType = targetType,
            existingInCategory = existingInCategory,
            onDismiss = { multiNumberContact = null },
            onChooseNumber = { option ->
                val dup = ContactDeduplicator.findExistingDuplicate(
                    existingParties = existingInCategory,
                    targetType = targetType,
                    contactName = contact.displayName,
                    selectedNumber = option.number
                )
                multiNumberContact = null
                if (dup != null) {
                    val label = if (targetType == PartyType.CUSTOMER) "Customer" else "Supplier"
                    onNotifyMessage("${dup.name} (${dup.mobile.ifBlank { option.number }}) is already saved in $label")
                } else {
                    onSelectContactNumber(contact.displayName, option.number)
                }
            }
        )
    }
}

@Composable
private fun MultiNumberChoiceDialog(
    contact: PhoneContactItem,
    targetType: PartyType,
    existingInCategory: List<Party>,
    onDismiss: () -> Unit,
    onChooseNumber: (PhoneNumberOption) -> Unit
) {
    val categoryLabel = if (targetType == PartyType.CUSTOMER) "Customer" else "Supplier"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(contact.displayName, fontWeight = FontWeight.Bold)
                Text(
                    text = "Select mobile number to save as $categoryLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MdTextSecondary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                contact.numbers.forEachIndexed { idx, option ->
                    val alreadySaved = ContactDeduplicator.findExistingDuplicate(
                        existingParties = existingInCategory,
                        targetType = targetType,
                        contactName = contact.displayName,
                        selectedNumber = option.number
                    ) != null
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (alreadySaved) MdEmeraldBg.copy(alpha = 0.45f) else MdIceContainer,
                        border = BorderStroke(1.dp, if (alreadySaved) MdEmerald else MdTileBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChooseNumber(option) }
                            .testTag("multi_number_option_$idx")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Phone,
                                    contentDescription = null,
                                    tint = if (alreadySaved) MdEmerald else MdRoyalBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = option.number,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = option.typeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MdTextSecondary
                                    )
                                }
                            }
                            if (alreadySaved) {
                                Text(
                                    text = "Saved",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MdEmerald
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PartyDetailView(
    party: Party,
    invoices: List<Invoice>,
    transactions: List<TransactionRecord>,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSettle: () -> Unit
) {
    BackHandler(onBack = onBack)
    val isCustomer = party.partyType == PartyType.CUSTOMER.value
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(party.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Edit") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MdCrimson) }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${party.partyCode} • ${if (isCustomer) "Customer (Debitor)" else "Seller / Supplier (Creditor)"}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        if (party.businessName.isNotBlank()) Text("Business: ${party.businessName}")
                        if (party.contactPerson.isNotBlank()) Text("Contact Person: ${party.contactPerson}")
                        if (party.mobile.isNotBlank() || party.whatsapp.isNotBlank()) {
                            val phoneLine = buildString {
                                if (party.mobile.isNotBlank()) append("Mobile: ${party.mobile}")
                                if (party.whatsapp.isNotBlank()) {
                                    if (isNotEmpty()) append("  •  ")
                                    append("WhatsApp: ${party.whatsapp}")
                                }
                            }
                            Text(phoneLine)
                        }
                        if (party.gstin.isNotBlank()) Text("GSTIN: ${party.gstin}")
                        if (party.address.isNotBlank()) Text("Address: ${party.address}")
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(if (isCustomer) "Total Sales" else "Total Purchases", style = MaterialTheme.typography.bodySmall)
                                Text(FormatUtils.formatInr(party.totalVolume), fontWeight = FontWeight.Bold)
                            }
                            Column {
                                Text(if (isCustomer) "Total Received" else "Total Paid", style = MaterialTheme.typography.bodySmall)
                                Text(FormatUtils.formatInr(party.totalSettled), fontWeight = FontWeight.Bold, color = MdEmerald)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(if (isCustomer) "Pending Due" else "Remaining Payable", style = MaterialTheme.typography.bodySmall)
                                Text(FormatUtils.formatInr(party.currentBalance), fontWeight = FontWeight.Bold, color = MdCrimson)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Button(onClick = onSettle, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isCustomer) "Record Receipt" else "Record Payment")
                        }
                    }
                }
            }

            item { Text("Invoice History (${invoices.size})", style = MaterialTheme.typography.titleMedium) }
            items(invoices, key = { it.id }) { inv ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(inv.invoiceNumber, fontWeight = FontWeight.SemiBold)
                            Text("${FormatUtils.formatDate(inv.invoiceDateEpoch)} • ${inv.status}", style = MaterialTheme.typography.bodySmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(FormatUtils.formatInr(inv.grandTotal), fontWeight = FontWeight.Bold)
                            Text("Bal: ${FormatUtils.formatInr(inv.remainingAmount)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item { Text("Payment & Ledger History (${transactions.size})", style = MaterialTheme.typography.titleMedium) }
            items(transactions, key = { it.id }) { tx ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${tx.txType} (${tx.paymentMode})", fontWeight = FontWeight.Medium)
                            Text("${FormatUtils.formatDate(tx.txDateEpoch)} • ${tx.note}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(FormatUtils.formatInr(tx.amount), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${party.name}?") },
            text = { Text("Safeguard check: Parties with linked invoices or transactions cannot be deleted.") },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun PartyFormDialog(
    partyType: PartyType,
    initial: Party?,
    allowTypeSwitch: Boolean = false,
    onChangeType: (PartyType) -> Unit = {},
    onPickFromContacts: (((contactName: String, selectedNumber: String) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (Party) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var contactPerson by remember { mutableStateOf(initial?.contactPerson.orEmpty()) }
    var businessName by remember { mutableStateOf(initial?.businessName.orEmpty()) }
    var mobile by remember { mutableStateOf(initial?.mobile.orEmpty()) }
    var whatsapp by remember { mutableStateOf(initial?.whatsapp.orEmpty()) }
    var address by remember { mutableStateOf(initial?.address.orEmpty()) }
    var gstin by remember { mutableStateOf(initial?.gstin.orEmpty()) }
    var openingBalance by remember { mutableStateOf((initial?.openingBalance ?: 0.0).toString()) }
    var code by remember { mutableStateOf(initial?.partyCode.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .widthIn(max = 460.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Text(
                if (initial == null) {
                    if (partyType == PartyType.CUSTOMER) "Add Customer" else "Add Seller / Supplier"
                } else "Edit ${initial.name}"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (allowTypeSwitch && initial == null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = partyType == PartyType.CUSTOMER,
                            onClick = { onChangeType(PartyType.CUSTOMER) },
                            label = { Text("Customer") },
                            modifier = Modifier.testTag("dialog_type_customer")
                        )
                        FilterChip(
                            selected = partyType == PartyType.SUPPLIER,
                            onClick = { onChangeType(PartyType.SUPPLIER) },
                            label = { Text("Supplier") },
                            modifier = Modifier.testTag("dialog_type_supplier")
                        )
                    }
                }
                if (onPickFromContacts != null) {
                    OutlinedButton(
                        onClick = {
                            onPickFromContacts { pickedName, pickedNumber ->
                                if (name.isBlank() && pickedName.isNotBlank()) name = pickedName
                                mobile = pickedNumber
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("form_pick_contact_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contacts,
                            contentDescription = null,
                            tint = MdRoyalBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Select Number from Phone Contacts", color = MdRoyalBlue)
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (partyType == PartyType.SUPPLIER) {
                    OutlinedTextField(value = contactPerson, onValueChange = { contactPerson = it }, label = { Text("Contact Person") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = businessName, onValueChange = { businessName = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Mobile Number") },
                    trailingIcon = if (onPickFromContacts != null) {
                        {
                            IconButton(
                                onClick = {
                                    onPickFromContacts { pickedName, pickedNumber ->
                                        if (name.isBlank() && pickedName.isNotBlank()) name = pickedName
                                        mobile = pickedNumber
                                    }
                                },
                                modifier = Modifier.testTag("form_mobile_contact_icon")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = "Select mobile number from phone contacts",
                                    tint = MdRoyalBlue
                                )
                            }
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("form_mobile_input")
                )
                OutlinedTextField(
                    value = whatsapp,
                    onValueChange = { whatsapp = it },
                    label = { Text("WhatsApp Number") },
                    trailingIcon = if (onPickFromContacts != null) {
                        {
                            IconButton(
                                onClick = {
                                    onPickFromContacts { _, pickedNumber ->
                                        whatsapp = pickedNumber
                                    }
                                },
                                modifier = Modifier.testTag("form_whatsapp_contact_icon")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = "Select WhatsApp number from phone contacts",
                                    tint = MdRoyalBlue
                                )
                            }
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("GST Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                if (initial == null) {
                    OutlinedTextField(value = openingBalance, onValueChange = { openingBalance = it }, label = { Text("Opening Balance (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Party ID / Code (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) {
                    onSave(
                        (initial ?: Party(partyType = partyType.value)).copy(
                            partyType = partyType.value,
                            partyCode = code.trim(),
                            name = name.trim(),
                            contactPerson = contactPerson.trim(),
                            businessName = businessName.trim(),
                            mobile = mobile.trim(),
                            whatsapp = whatsapp.trim(),
                            address = address.trim(),
                            gstin = gstin.trim(),
                            openingBalance = openingBalance.toDoubleOrNull() ?: 0.0,
                            notes = notes.trim()
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun PartySettlementDialog(
    party: Party,
    bankAccounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSubmit: (amount: Double, mode: PaymentMode, bankId: String, note: String) -> Unit
) {
    val isCustomer = party.partyType == PartyType.CUSTOMER.value
    var amountText by remember { mutableStateOf(if (party.currentBalance > 0) party.currentBalance.toString() else "") }
    var mode by remember { mutableStateOf(PaymentMode.CASH) }
    var bankId by remember(bankAccounts) { mutableStateOf(bankAccounts.firstOrNull()?.id.orEmpty()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isCustomer) "Receipt from ${party.name}" else "Payment to ${party.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pending Balance: ${FormatUtils.formatInr(party.currentBalance)}")
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == PaymentMode.CASH, onClick = { mode = PaymentMode.CASH }, label = { Text("CASH") })
                    FilterChip(selected = mode == PaymentMode.BANK, onClick = { mode = PaymentMode.BANK }, label = { Text("BANK") })
                }
                if (mode == PaymentMode.BANK && bankAccounts.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        bankAccounts.forEach { b ->
                            FilterChip(selected = bankId == b.id, onClick = { bankId = b.id }, label = { Text(b.bankName) })
                        }
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note / Ref #") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                if (amt > 0.0) onSubmit(amt, mode, bankId, note)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
