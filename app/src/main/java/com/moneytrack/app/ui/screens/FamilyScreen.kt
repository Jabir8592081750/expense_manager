package com.moneytrack.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.components.HeroCard
import com.moneytrack.app.ui.components.SectionCard
import com.moneytrack.app.ui.theme.HeroExpense
import com.moneytrack.app.ui.theme.HeroIncome
import com.moneytrack.app.ui.theme.OnHero
import com.moneytrack.app.ui.theme.OnHeroMuted
import com.moneytrack.app.ui.theme.expenseColor
import com.moneytrack.app.ui.theme.incomeColor
import com.moneytrack.app.util.formatMoney
import com.moneytrack.app.util.shortDayFormatter
import com.moneytrack.app.util.toLocalDate

private const val WHAT_IS_SHARED =
    "When sharing is on, your household can see your transactions (amount, category, note, date, payment method) and your savings pots with their deposits. " +
        "Your bank SMS texts, login and password are never shared. You can turn sharing off at any time, and your data is removed from the server straight away."

class FamilyActions(
    val test: (url: String, onDone: (String?) -> Unit) -> Unit,
    val create: (url: String, name: String, household: String, onDone: (String?) -> Unit) -> Unit,
    val join: (url: String, name: String, code: String, share: Boolean, onDone: (String?) -> Unit) -> Unit,
    val setSharing: (Boolean) -> Unit,
    val newCode: (onDone: (String?) -> Unit) -> Unit,
    val leave: (onDone: (String?) -> Unit) -> Unit,
    val syncNow: (onDone: (String?) -> Unit) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyScreen(s: UiState, defaultName: String, actions: FamilyActions, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Family sharing") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        if (s.family.joined && s.family.household != null) JoinedView(s, pad, actions)
        else SetupView(s, pad, defaultName, actions)
    }
}

@Composable
private fun SetupView(s: UiState, pad: PaddingValues, defaultName: String, actions: FamilyActions) {
    val ctx = LocalContext.current
    var mode by rememberSaveable { mutableStateOf(0) } // 0 create, 1 join
    var url by rememberSaveable { mutableStateOf(s.family.serverUrl) }
    var name by rememberSaveable { mutableStateOf(defaultName) }
    var household by rememberSaveable { mutableStateOf("Our family") }
    var code by rememberSaveable { mutableStateOf("") }
    var share by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val done: (String?) -> Unit = { e -> busy = false; error = e }

    LazyColumn(
        Modifier.fillMaxSize().padding(pad).imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            HeroCard {
                Text("👨‍👩‍👧", style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(8.dp))
                Text("Budget together", style = MaterialTheme.typography.headlineSmall, color = OnHero)
                Text(
                    "Create a household, share the invite code, and see each other's spending and shared savings pots live.",
                    style = MaterialTheme.typography.bodyMedium, color = OnHeroMuted,
                )
            }
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Create household", "Join with code").forEachIndexed { i, l ->
                    SegmentedButton(selected = mode == i, onClick = { mode = i; error = null }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(l) }
                }
            }
        }
        item {
            SectionCard {
                OutlinedTextField(
                    url, { url = it.trim(); error = null },
                    label = { Text("Server address") },
                    placeholder = { Text("yourdomain.com/moneytracker") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(enabled = url.isNotBlank() && !busy, onClick = {
                    busy = true
                    actions.test(url) { e -> busy = false; error = e; if (e == null) Toast.makeText(ctx, "Server is working ✓", Toast.LENGTH_SHORT).show() }
                }) { Text("Test server") }
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                if (mode == 0) {
                    OutlinedTextField(household, { household = it.take(60) }, label = { Text("Household name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else {
                    OutlinedTextField(
                        code, { code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(8); error = null },
                        label = { Text("Invite code") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Share my transactions and savings", style = MaterialTheme.typography.bodyLarge)
                            Text("You can change this anytime", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = share, onCheckedChange = { share = it })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(WHAT_IS_SHARED, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = expenseColor(), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    enabled = !busy && url.isNotBlank() && name.isNotBlank() && (mode == 0 || code.length == 8),
                    onClick = {
                        busy = true
                        if (mode == 0) actions.create(url, name, household, done) else actions.join(url, name, code, share, done)
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    if (busy) CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                    else Text(if (mode == 0) "Create household" else "Join household")
                }
            }
        }
    }
}

@Composable
private fun JoinedView(s: UiState, pad: PaddingValues, actions: FamilyActions) {
    val ctx = LocalContext.current
    val f = s.family
    val h = f.household!!
    var confirmLeave by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val cur = s.currency

    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            HeroCard {
                Text(h.name.uppercase(), style = MaterialTheme.typography.labelMedium, color = OnHeroMuted)
                Spacer(Modifier.height(6.dp))
                val inc = s.familyPeriod.filter { it.sharing || it.isMe }.sumOf { it.income }
                val exp = s.familyPeriod.filter { it.sharing || it.isMe }.sumOf { it.expense }
                Text("Family spending · ${s.period.label()}", style = MaterialTheme.typography.bodyMedium, color = OnHeroMuted)
                Text(formatMoney(exp, cur), style = MaterialTheme.typography.displaySmall, color = OnHero, maxLines = 1)
                Spacer(Modifier.height(12.dp))
                s.familyPeriod.forEach { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (m.isMe) "${m.name} (you)" else m.name, Modifier.weight(1f), color = OnHero)
                        if (m.sharing || m.isMe) {
                            Text("+" + formatMoney(m.income, cur, false), color = HeroIncome, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.width(10.dp))
                            Text("−" + formatMoney(m.expense, cur, false), color = HeroExpense, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("not sharing", color = OnHeroMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (inc > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text("Family income ${formatMoney(inc, cur, false)}", color = OnHeroMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            SectionCard(title = "My sharing") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Share my transactions and savings", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (f.sharing) "On: your household can see them" else "Off: nothing of yours is on the server",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (f.sharing) incomeColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = f.sharing, onCheckedChange = actions.setSharing)
                }
                Spacer(Modifier.height(8.dp))
                Text(WHAT_IS_SHARED, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            SectionCard(title = "Invite code") {
                Text(h.inviteCode.chunked(4).joinToString(" "), fontFamily = FontFamily.Monospace, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("Your partner installs Money Tracker, opens Settings > Family sharing > Join with code, and enters this code.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row {
                    TextButton(onClick = {
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Invite code", h.inviteCode))
                        Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text("Copy") }
                    TextButton(onClick = {
                        val text = "Join our Money Tracker household \"${h.name}\".\nServer: ${f.serverUrl}\nInvite code: ${h.inviteCode}"
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share invite"))
                    }) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("Share") }
                    TextButton(onClick = { actions.newCode { e -> msg = e ?: "New code created. The old one no longer works." } }) { Text("New code") }
                }
            }
        }
        item {
            SectionCard(title = "Members") {
                h.members.forEach { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (m.id == h.me) "${m.name} (you)" else m.name, Modifier.weight(1f))
                        val sharing = if (m.id == h.me) f.sharing else m.sharing
                        Text(
                            if (sharing) "Sharing" else "Not sharing",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (sharing) incomeColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider()
                Spacer(Modifier.height(6.dp))
                val status = when {
                    f.error != null -> "Sync problem: ${f.error}"
                    f.lastSync > 0 -> "Synced ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(f.lastSync))}"
                    else -> "Not synced yet"
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = if (f.error != null) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant)
                Row {
                    TextButton(onClick = { actions.syncNow { e -> msg = e ?: "Up to date" } }) { Text("Sync now") }
                    TextButton(onClick = { confirmLeave = true }) { Text("Leave household", color = expenseColor()) }
                }
            }
        }
        if (s.familyTransactions.isNotEmpty()) {
            item { Text("Family activity this month", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp)) }
            items(s.familyTransactions.take(40), key = { it.first + it.second.uid }) { (who, t) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.emoji, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.category, style = MaterialTheme.typography.bodyLarge)
                        Text(listOf(who, t.date.toLocalDate().format(shortDayFormatter), t.note).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    val inc = t.type == "INCOME"
                    Text((if (inc) "+" else "-") + formatMoney(t.amount, cur), color = if (inc) incomeColor() else expenseColor(), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    msg?.let { m ->
        AlertDialog(onDismissRequest = { msg = null }, text = { Text(m) }, confirmButton = { TextButton(onClick = { msg = null }) { Text("OK") } })
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave ${h.name}?") },
            text = { Text("Your shared data is removed from the server and you'll stop seeing the others. Your own data on this phone stays.") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; actions.leave { e -> if (e != null) msg = e } }) { Text("Leave") } },
            dismissButton = { OutlinedButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
        )
    }
}
