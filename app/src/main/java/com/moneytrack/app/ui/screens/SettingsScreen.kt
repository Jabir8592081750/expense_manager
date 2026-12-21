package com.moneytrack.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Switch
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moneytrack.app.data.Category
import com.moneytrack.app.data.PayType
import com.moneytrack.app.data.PaymentMethod
import com.moneytrack.app.data.TxType
import com.moneytrack.app.sms.SimOption
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.components.CategoryBadge
import com.moneytrack.app.ui.components.SectionCard

val Currencies = listOf("AED", "USD", "EUR", "GBP", "INR", "PKR", "SAR", "QAR", "OMR", "KWD", "BHD", "PHP", "EGP", "BDT", "LKR", "NPR")

private val Palette = listOf(
    0xFFEF6C00, 0xFF2E7D32, 0xFF1565C0, 0xFF6A1B9A, 0xFFC2185B, 0xFFD32F2F,
    0xFF00838F, 0xFFF9A825, 0xFF5D4037, 0xFF283593, 0xFF00695C, 0xFF616161,
)

private sealed interface SettingsDialog {
    data object Currency : SettingsDialog
    data object StartDay : SettingsDialog
    data class EditCategory(val category: Category?) : SettingsDialog
    data class EditPayment(val method: PaymentMethod?) : SettingsDialog
    data object ChangePassword : SettingsDialog
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    s: UiState,
    padding: PaddingValues,
    onCurrency: (String) -> Unit,
    onStartDay: (Int) -> Unit,
    onSaveCategory: (Category) -> Unit,
    onDeleteCategory: (Category) -> Unit,
    onSavePaymentMethod: (PaymentMethod) -> Unit,
    onDeletePaymentMethod: (PaymentMethod) -> Unit,
    onExport: () -> Unit,
    onTheme: (String) -> Unit,
    onSmsToggle: (Boolean) -> Unit,
    onScanInbox: () -> Unit,
    sims: List<SimOption>,
    monitoredSims: Set<String>?,
    hasPhonePermission: Boolean,
    onRequestSimAccess: () -> Unit,
    onToggleSim: (subId: Int, on: Boolean) -> Unit,
    userEmail: String,
    biometricAvailable: Boolean,
    biometricEnabled: Boolean,
    onBiometricToggle: (Boolean) -> Unit,
    onChangePassword: (old: String, new: String) -> Boolean,
    onLock: () -> Unit,
    onOpenFamily: () -> Unit,
    onOpenTerminal: () -> Unit,
    onLogout: () -> Unit,
    versionName: String,
    onCheckUpdate: () -> Unit,
) {
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "Family sharing") {
                ListItem(
                    headlineContent = { Text(if (s.family.joined) s.family.household?.name ?: "Household" else "Budget together") },
                    supportingContent = {
                        Text(
                            if (s.family.joined) "${s.family.household?.members?.size ?: 1} members · your sharing is ${if (s.family.sharing) "on" else "off"}"
                            else "Share spending and savings pots with your family",
                        )
                    },
                    leadingContent = { Icon(Icons.Default.Groups, null) },
                    modifier = Modifier.clickable(onClick = onOpenFamily),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        item {
            SectionCard(title = "Tools") {
                ListItem(
                    headlineContent = { Text("Terminal") },
                    supportingContent = { Text("Run shell commands on this device (as the app's own user)") },
                    leadingContent = { Icon(Icons.Default.Terminal, null) },
                    modifier = Modifier.clickable(onClick = onOpenTerminal),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                ListItem(
                    headlineContent = { Text("Log out") },
                    supportingContent = { Text("Sign out of this account and return to the login screen") },
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                    modifier = Modifier.clickable(onClick = onLogout),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        item {
            SectionCard(title = "Bank SMS tracking") {
                ListItem(
                    headlineContent = { Text("Track bank SMS") },
                    supportingContent = { Text("Pop up a notification when your bank texts a debit or credit, so you can categorize it") },
                    leadingContent = { Icon(Icons.Default.Sms, null) },
                    trailingContent = { Switch(checked = s.smsEnabled, onCheckedChange = onSmsToggle) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                if (s.smsEnabled) {
                    ListItem(
                        headlineContent = { Text("Scan recent SMS") },
                        supportingContent = { Text("Find bank transactions from the last 30 days") },
                        leadingContent = { Icon(Icons.Default.Refresh, null) },
                        modifier = Modifier.clickable(onClick = onScanInbox),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    if (!hasPhonePermission || sims.isEmpty()) {
                        ListItem(
                            headlineContent = { Text("Choose which SIMs to monitor") },
                            supportingContent = { Text("Allow SIM access so you can exclude your company SIM from tracking") },
                            leadingContent = { Icon(Icons.Default.SimCard, null) },
                            modifier = Modifier.clickable(onClick = onRequestSimAccess),
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    } else {
                        Text(
                            "SIMs to monitor",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                        )
                        sims.forEach { sim ->
                            val on = monitoredSims == null || sim.subId.toString() in monitoredSims
                            ListItem(
                                headlineContent = { Text(sim.label) },
                                supportingContent = { Text("SIM ${sim.slot + 1}" + if (on) "" else " · not monitored") },
                                leadingContent = { Icon(Icons.Default.SimCard, null) },
                                trailingContent = { Switch(checked = on, onCheckedChange = { onToggleSim(sim.subId, it) }) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                        }
                    }
                }
            }
        }
        item {
            SectionCard(title = "Payment methods", action = {
                TextButton(onClick = { dialog = SettingsDialog.EditPayment(null) }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Add")
                }
            }) {
                if (s.paymentMethods.isEmpty()) {
                    Text("Add your cards, bank and wallet so you can pick them when adding an expense.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Tap one to edit. For cards only the last 4 digits are stored.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    s.paymentMethods.forEach { m ->
                        Row(
                            Modifier.fillMaxWidth().clickable { dialog = SettingsDialog.EditPayment(m) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(32.dp).background(Color(m.color).copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                                Text(if (m.last4.isNotBlank()) "••" else "💳", style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(m.display, Modifier.weight(1f))
                            Text(
                                if (m.isCredit) "Credit card" else m.type.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        item {
            SectionCard(title = "Appearance") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEachIndexed { i, (k, l) ->
                        SegmentedButton(selected = s.theme == k, onClick = { onTheme(k) }, shape = SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) }
                    }
                }
            }
        }
        item {
            SectionCard(title = "Account & security") {
                ListItem(
                    headlineContent = { Text("Signed in as") },
                    supportingContent = { Text(userEmail) },
                    leadingContent = { Icon(Icons.Default.Person, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                if (biometricAvailable) {
                    ListItem(
                        headlineContent = { Text("Fingerprint unlock") },
                        leadingContent = { Icon(Icons.Default.Fingerprint, null) },
                        trailingContent = { Switch(checked = biometricEnabled, onCheckedChange = onBiometricToggle) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
                ListItem(
                    headlineContent = { Text("Change password") },
                    leadingContent = { Icon(Icons.Default.Key, null) },
                    modifier = Modifier.clickable { dialog = SettingsDialog.ChangePassword },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                ListItem(
                    headlineContent = { Text("Lock app now") },
                    leadingContent = { Icon(Icons.Default.Lock, null) },
                    modifier = Modifier.clickable(onClick = onLock),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        item {
            SectionCard(title = "General") {
                ListItem(
                    headlineContent = { Text("Currency") },
                    supportingContent = { Text(s.currency) },
                    modifier = Modifier.clickable { dialog = SettingsDialog.Currency },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                ListItem(
                    headlineContent = { Text("Month starts on") },
                    supportingContent = {
                        Text(if (s.monthStartDay == 1) "1st (calendar month)" else "Day ${s.monthStartDay} of each month (e.g. salary day)")
                    },
                    modifier = Modifier.clickable { dialog = SettingsDialog.StartDay },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                ListItem(
                    headlineContent = { Text("Export to CSV") },
                    supportingContent = { Text("Save all transactions and savings as a spreadsheet file") },
                    leadingContent = { Icon(Icons.Default.FileDownload, null) },
                    modifier = Modifier.clickable(onClick = onExport),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        item {
            SectionCard(title = "Categories", action = {
                TextButton(onClick = { dialog = SettingsDialog.EditCategory(null) }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Add")
                }
            }) {
                Text("Tap a category to rename or delete it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(s.categories, key = { it.id }) { c ->
            Row(
                Modifier.fillMaxWidth().clickable { dialog = SettingsDialog.EditCategory(c) }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryBadge(c, 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(c.name, Modifier.weight(1f))
                Text(if (c.type == TxType.INCOME) "Income" else "Expense", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            SectionCard(title = "App updates") {
                ListItem(
                    headlineContent = { Text("Check for updates") },
                    supportingContent = { Text("Version $versionName · installs the latest build from GitHub") },
                    leadingContent = { Icon(Icons.Default.Refresh, null) },
                    modifier = Modifier.clickable(onClick = onCheckUpdate),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        item {
            Text(
                "Money Tracker keeps all your data on this phone only. Export to CSV regularly if you want a backup.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
        }
    }

    when (val d = dialog) {
        SettingsDialog.Currency -> {
            var custom by remember { mutableStateOf(if (s.currency in Currencies) "" else s.currency) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Currency") },
                text = {
                    Column {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Currencies.forEach { c ->
                                FilterChip(selected = s.currency == c, onClick = { onCurrency(c); dialog = null }, label = { Text(c) })
                            }
                        }
                        OutlinedTextField(
                            custom,
                            { custom = it.uppercase().take(5) },
                            label = { Text("Other (e.g. JPY or ₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        )
                    }
                },
                confirmButton = { TextButton(enabled = custom.isNotBlank(), onClick = { onCurrency(custom.trim()); dialog = null }) { Text("Use other") } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Close") } },
            )
        }
        SettingsDialog.StartDay -> {
            var text by remember { mutableStateOf(s.monthStartDay.toString()) }
            val day = text.toIntOrNull()
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Month starts on day") },
                text = {
                    Column {
                        Text("If you're paid on the 25th, set 25 so each budget month runs 25th to 24th.", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.size(8.dp))
                        OutlinedTextField(
                            text,
                            { v -> if (v.length <= 2 && v.all { it.isDigit() }) text = v },
                            label = { Text("Day (1–28)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                },
                confirmButton = { TextButton(enabled = day != null && day in 1..28, onClick = { onStartDay(day!!); dialog = null }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
            )
        }
        is SettingsDialog.EditCategory -> {
            val c = d.category
            var name by remember(c) { mutableStateOf(c?.name ?: "") }
            var emoji by remember(c) { mutableStateOf(c?.emoji ?: "🏷️") }
            var color by remember(c) { mutableStateOf(c?.color ?: Palette.first()) }
            var type by remember(c) { mutableStateOf(c?.type ?: TxType.EXPENSE) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(if (c == null) "New category" else "Edit category") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (c == null) {
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                listOf(TxType.EXPENSE to "Expense", TxType.INCOME to "Income").forEachIndexed { i, (t, l) ->
                                    SegmentedButton(selected = type == t, onClick = { type = t }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(l) }
                                }
                            }
                        }
                        OutlinedTextField(name, { name = it.take(30) }, label = { Text("Name") }, singleLine = true)
                        OutlinedTextField(emoji, { emoji = it.take(8) }, label = { Text("Emoji") }, singleLine = true)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Palette.forEach { p ->
                                Box(
                                    Modifier.size(if (p == color) 32.dp else 26.dp).background(Color(p), CircleShape).clickable { color = p },
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = name.isNotBlank() && emoji.isNotBlank(), onClick = {
                        onSaveCategory(Category(id = c?.id ?: 0, name = name.trim(), emoji = emoji.trim(), color = color, type = type))
                        dialog = null
                    }) { Text("Save") }
                },
                dismissButton = {
                    Row {
                        if (c != null) TextButton(onClick = { onDeleteCategory(c); dialog = null }) { Text("Delete") }
                        TextButton(onClick = { dialog = null }) { Text("Cancel") }
                    }
                },
            )
        }
        is SettingsDialog.EditPayment -> {
            val m = d.method
            var label by remember(m) { mutableStateOf(m?.label ?: "") }
            var last4 by remember(m) { mutableStateOf(m?.last4 ?: "") }
            var type by remember(m) { mutableStateOf(m?.type ?: PayType.CARD) }
            var isCredit by remember(m) { mutableStateOf(m?.isCredit ?: false) }
            var color by remember(m) { mutableStateOf(m?.color ?: Palette.first()) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(if (m == null) "New payment method" else "Edit payment method") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            PayType.values().forEachIndexed { i, t ->
                                SegmentedButton(
                                    selected = type == t,
                                    onClick = { type = t; if (t != PayType.CARD) isCredit = false },
                                    shape = SegmentedButtonDefaults.itemShape(i, PayType.values().size),
                                ) { Text(t.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            }
                        }
                        OutlinedTextField(label, { label = it.take(30) }, label = { Text("Name (e.g. HSBC, Emirates NBD)") }, singleLine = true)
                        if (type == PayType.CARD) {
                            OutlinedTextField(
                                last4,
                                { v -> if (v.length <= 4 && v.all { it.isDigit() }) last4 = v },
                                label = { Text("Last 4 digits") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            ListItem(
                                headlineContent = { Text("Credit card") },
                                supportingContent = { Text("Tracked and budgeted on the Audit tab") },
                                trailingContent = { Switch(checked = isCredit, onCheckedChange = { isCredit = it }) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Palette.forEach { p ->
                                Box(Modifier.size(if (p == color) 32.dp else 26.dp).background(Color(p), CircleShape).clickable { color = p })
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = label.isNotBlank(), onClick = {
                        onSavePaymentMethod(
                            PaymentMethod(
                                id = m?.id ?: 0,
                                label = label.trim(),
                                type = type,
                                last4 = if (type == PayType.CARD) last4 else "",
                                color = color,
                                isCredit = type == PayType.CARD && isCredit,
                            ),
                        )
                        dialog = null
                    }) { Text("Save") }
                },
                dismissButton = {
                    Row {
                        if (m != null) TextButton(onClick = { onDeletePaymentMethod(m); dialog = null }) { Text("Delete") }
                        TextButton(onClick = { dialog = null }) { Text("Cancel") }
                    }
                },
            )
        }
        SettingsDialog.ChangePassword -> {
            var old by remember { mutableStateOf("") }
            var new1 by remember { mutableStateOf("") }
            var new2 by remember { mutableStateOf("") }
            var err by remember { mutableStateOf<String?>(null) }
            val pwKb = KeyboardOptions(keyboardType = KeyboardType.Password)
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Change password") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(old, { old = it; err = null }, label = { Text("Current password") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = pwKb)
                        OutlinedTextField(new1, { new1 = it; err = null }, label = { Text("New password (6+ characters)") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = pwKb)
                        OutlinedTextField(new2, { new2 = it; err = null }, label = { Text("Confirm new password") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = pwKb)
                        err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    }
                },
                confirmButton = {
                    TextButton(enabled = new1.length >= 6 && new1 == new2, onClick = {
                        if (onChangePassword(old, new1)) dialog = null else err = "Current password is wrong"
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
            )
        }
        null -> {}
    }
}
