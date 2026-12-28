package com.moneytrack.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.moneytrack.app.data.Cycle
import com.moneytrack.app.data.RecurringKind
import com.moneytrack.app.data.RecurringPayment
import com.moneytrack.app.data.RecurringRun
import com.moneytrack.app.data.SUBSCRIPTIONS_CATEGORY
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.components.AmountField
import com.moneytrack.app.ui.components.CategoryBadge
import com.moneytrack.app.ui.components.EmptyState
import com.moneytrack.app.ui.components.HeroCard
import com.moneytrack.app.ui.components.SectionCard
import com.moneytrack.app.ui.theme.OnHero
import com.moneytrack.app.ui.theme.OnHeroMuted
import com.moneytrack.app.ui.theme.expenseColor
import com.moneytrack.app.ui.theme.incomeColor
import com.moneytrack.app.util.dayFormatter
import com.moneytrack.app.util.formatMoney
import com.moneytrack.app.util.parseAmount
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

fun dueLabel(epochDay: Long): String {
    val days = ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.ofEpochDay(epochDay))
    return when {
        days < 0 -> "Overdue"
        days == 0L -> "Due today"
        days == 1L -> "Due tomorrow"
        days < 7 -> "Due in $days days"
        else -> "Due " + LocalDate.ofEpochDay(epochDay).format(dayFormatter)
    }
}

private fun cycleLabel(c: Cycle) = when (c) { Cycle.WEEKLY -> "weekly"; Cycle.MONTHLY -> "monthly"; Cycle.YEARLY -> "yearly" }

private fun monthlyEquivalent(r: RecurringPayment) = when (r.cycle) {
    Cycle.WEEKLY -> r.amount * 52 / 12
    Cycle.MONTHLY -> r.amount
    Cycle.YEARLY -> r.amount / 12
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringScreen(
    s: UiState,
    initialTab: Int,
    onBack: () -> Unit,
    onAdd: (RecurringKind) -> Unit,
    onEdit: (Long) -> Unit,
    onToggle: (RecurringPayment, Boolean) -> Unit,
    onUndoRun: (RecurringRun) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(initialTab.coerceIn(0, 2)) }
    var confirmUndo by remember { mutableStateOf<RecurringRun?>(null) }
    val cur = s.currency
    val byId = s.recurring.associateBy { it.id }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Subscriptions & payments") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        floatingActionButton = {
            if (tab < 2) ExtendedFloatingActionButton(
                onClick = { onAdd(if (tab == 0) RecurringKind.SUBSCRIPTION else RecurringKind.SCHEDULED) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(if (tab == 0) "Add subscription" else "Add payment") },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                listOf("Subscriptions", "Scheduled", "History").forEachIndexed { i, l ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(l) })
                }
            }
            if (tab < 2) {
                val kind = if (tab == 0) RecurringKind.SUBSCRIPTION else RecurringKind.SCHEDULED
                val list = s.recurring.filter { it.kind == kind }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        HeroCard {
                            val active = list.filter { it.active }
                            Text(if (tab == 0) "SUBSCRIPTIONS PER MONTH" else "SCHEDULED PER MONTH", style = MaterialTheme.typography.labelMedium, color = OnHeroMuted)
                            Spacer(Modifier.height(6.dp))
                            Text(formatMoney(active.sumOf { monthlyEquivalent(it) }, cur), style = MaterialTheme.typography.displaySmall, color = OnHero, maxLines = 1)
                            Text("${active.size} active · ${list.size - active.size} paused", style = MaterialTheme.typography.bodyMedium, color = OnHeroMuted)
                        }
                    }
                    if (list.isEmpty()) {
                        item {
                            EmptyState(
                                if (tab == 0) "🔁" else "📅",
                                if (tab == 0) "No subscriptions yet" else "No scheduled payments yet",
                                if (tab == 0) "Add things like Claude, Netflix or your gym. You'll get a reminder the day before each payment."
                                else "Add payments like rent or school fees. They're recorded automatically on the due date.",
                            )
                        }
                    }
                    items(list, key = { it.id }) { r ->
                        SectionCard(Modifier.clickable { onEdit(r.id) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CategoryBadge(s.categoryMap[r.categoryId])
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${formatMoney(r.amount, cur)} ${cycleLabel(r.cycle)} · ${r.paymentMethod}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        if (r.active) dueLabel(r.nextDate) else "Deactivated",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (r.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Switch(checked = r.active, onCheckedChange = { onToggle(r, it) })
                                    Text(if (r.active) "Active" else "Off", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (s.recurringRuns.isEmpty()) {
                        item { EmptyState("🧾", "No automatic payments yet", "Payments made by your subscriptions and scheduled payments show here, each with an Undo button.") }
                    }
                    items(s.recurringRuns, key = { it.id }) { run ->
                        val r = byId[run.recurringId]
                        SectionCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r?.name ?: "Deleted payment", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(
                                        LocalDate.ofEpochDay(run.dueDay).format(dayFormatter) + (r?.paymentMethod?.let { " · $it" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    "-" + formatMoney(run.amount, cur),
                                    color = if (run.undone) MaterialTheme.colorScheme.onSurfaceVariant else expenseColor(),
                                    textDecoration = if (run.undone) TextDecoration.LineThrough else null,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.width(6.dp))
                                if (run.undone) Text("Undone", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                else TextButton(onClick = { confirmUndo = run }) { Text("Undo") }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmUndo?.let { run ->
        AlertDialog(
            onDismissRequest = { confirmUndo = null },
            title = { Text("Undo this payment?") },
            text = { Text("${byId[run.recurringId]?.name ?: "This payment"} for ${formatMoney(run.amount, cur)} is removed from your expenses. The next due date doesn't change.") },
            confirmButton = { TextButton(onClick = { onUndoRun(run); confirmUndo = null }) { Text("Undo payment") } },
            dismissButton = { TextButton(onClick = { confirmUndo = null }) { Text("Keep") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditRecurringScreen(
    s: UiState,
    id: Long?,
    initialKind: RecurringKind,
    onSave: (RecurringPayment) -> Unit,
    onDelete: (RecurringPayment) -> Unit,
    onBack: () -> Unit,
) {
    val existing = id?.let { i -> s.recurring.firstOrNull { it.id == i } }
    val kind = existing?.kind ?: initialKind
    val defaultCat = s.expenseCategories.firstOrNull {
        it.name == if (kind == RecurringKind.SUBSCRIPTION) SUBSCRIPTIONS_CATEGORY else "Rent"
    }?.id ?: -1L
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var amount by rememberSaveable { mutableStateOf(existing?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    var categoryId by rememberSaveable { mutableStateOf(existing?.categoryId ?: defaultCat) }
    val methodLabels = s.paymentMethods.map { it.display }.ifEmpty { PaymentMethods }
    var method by rememberSaveable { mutableStateOf(existing?.paymentMethod ?: methodLabels.first()) }
    var day by rememberSaveable { mutableStateOf(existing?.nextDate ?: LocalDate.now().plusDays(1).toEpochDay()) }
    var cycle by rememberSaveable { mutableStateOf(existing?.cycle ?: Cycle.MONTHLY) }
    var active by rememberSaveable { mutableStateOf(existing?.active ?: true) }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val parsed = parseAmount(amount)
    val canSave = name.isNotBlank() && parsed != null && s.expenseCategories.any { it.id == categoryId }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            existing != null -> "Edit ${existing.name}"
                            kind == RecurringKind.SUBSCRIPTION -> "New subscription"
                            else -> "New scheduled payment"
                        },
                    )
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                name, { name = it.take(40) },
                label = { Text(if (kind == RecurringKind.SUBSCRIPTION) "Name, e.g. Claude Pro" else "Name, e.g. Rent") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            AmountField(amount, { amount = it }, "Amount (you can change it anytime)", s.currency)
            if (existing != null && parsed != null && parsed != existing.amount) {
                Text(
                    "New amount applies from the next payment. Previous payments keep ${formatMoney(existing.amount, s.currency)}.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text("Repeats", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(Cycle.WEEKLY to "Weekly", Cycle.MONTHLY to "Monthly", Cycle.YEARLY to "Yearly").forEachIndexed { i, (c, l) ->
                    SegmentedButton(selected = cycle == c, onClick = { cycle = c }, shape = SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) }
                }
            }

            OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.CalendarMonth, null)
                Spacer(Modifier.width(8.dp))
                Text("Next payment: " + LocalDate.ofEpochDay(day).format(dayFormatter))
            }

            Text("Pay with", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                methodLabels.forEach { m -> FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) }) }
            }

            Text("Category", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                s.expenseCategories.forEach { c ->
                    FilterChip(selected = c.id == categoryId, onClick = { categoryId = c.id }, label = { Text("${c.emoji} ${c.name}") })
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Active", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (active) "Recorded automatically on the due date, with a reminder the day before"
                        else "Paused: nothing is recorded until you turn it back on",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (active) incomeColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = active, onCheckedChange = { active = it })
            }

            OutlinedTextField(note, { note = it.take(100) }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Button(
                enabled = canSave,
                onClick = {
                    onSave(
                        RecurringPayment(
                            id = existing?.id ?: 0,
                            kind = kind,
                            name = name.trim(),
                            amount = parsed!!,
                            categoryId = categoryId,
                            paymentMethod = method,
                            nextDate = day,
                            cycle = cycle,
                            active = active,
                            note = note.trim(),
                            remindedFor = existing?.remindedFor ?: 0,
                        ),
                    )
                    onBack()
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Save") }
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = LocalDate.ofEpochDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${existing.name}?") },
            text = { Text("Payments already recorded stay in your history.") },
            confirmButton = { TextButton(onClick = { onDelete(existing); confirmDelete = false; onBack() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** Popup from the "due tomorrow" notification: keep it active (pick method, adjust amount) or deactivate. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DueReminderDialog(
    s: UiState,
    r: RecurringPayment,
    onActive: (method: String, amount: Double) -> Unit,
    onDeactivate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val methodLabels = s.paymentMethods.map { it.display }.ifEmpty { PaymentMethods }
    var method by remember(r.id) { mutableStateOf(r.paymentMethod) }
    var amount by remember(r.id) { mutableStateOf(if (r.amount % 1.0 == 0.0) r.amount.toLong().toString() else r.amount.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(r.name, style = MaterialTheme.typography.headlineSmall)
                Text(dueLabel(r.nextDate) + " · " + LocalDate.ofEpochDay(r.nextDate).format(dayFormatter), style = MaterialTheme.typography.bodyMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AmountField(amount, { amount = it }, "Amount", s.currency)
                Text("Pay with", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    methodLabels.forEach { m -> FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) }) }
                }
                Text(
                    "Active: it's recorded as an expense automatically on the due date. Deactivate: nothing is recorded until you turn it back on.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = parseAmount(amount) != null, onClick = { onActive(method, parseAmount(amount)!!) }) { Text("Active") }
        },
        dismissButton = { TextButton(onClick = onDeactivate) { Text("Deactivate", color = expenseColor()) } },
    )
}

/** Compact list for the home screen. */
@Composable
fun UpcomingPaymentsCard(s: UiState, onOpen: () -> Unit) {
    val upcoming = s.recurring.filter { it.active }.sortedBy { it.nextDate }.take(3)
    SectionCard(Modifier.clickable(onClick = onOpen), title = "Upcoming payments", action = { TextButton(onClick = onOpen) { Text("Manage") } }) {
        if (upcoming.isEmpty()) {
            Text("Add subscriptions like Claude, and scheduled payments like rent. They're recorded automatically.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            upcoming.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.categoryMap[r.categoryId]?.emoji ?: "🔁")
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.name, style = MaterialTheme.typography.bodyLarge)
                        Text(dueLabel(r.nextDate), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(formatMoney(r.amount, s.currency), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
