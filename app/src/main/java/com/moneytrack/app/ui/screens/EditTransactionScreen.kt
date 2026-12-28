package com.moneytrack.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.runtime.remember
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.moneytrack.app.data.Transaction
import com.moneytrack.app.data.TxType
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.components.AmountField
import com.moneytrack.app.util.dayFormatter
import com.moneytrack.app.util.parseAmount
import com.moneytrack.app.util.toEpochMillisNoon
import com.moneytrack.app.util.toLocalDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

val PaymentMethods = listOf("Cash", "Card", "Bank transfer", "Wallet")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditTransactionScreen(
    s: UiState,
    txId: Long?,
    initialType: TxType,
    onSave: (Transaction, Long?) -> Unit,
    onDelete: (Transaction) -> Unit,
    onBack: () -> Unit,
) {
    val existing = txId?.let { id -> s.allTransactions.firstOrNull { it.id == id } }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: initialType) }
    var amount by rememberSaveable { mutableStateOf(existing?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    var categoryId by rememberSaveable { mutableStateOf(existing?.categoryId ?: -1L) }
    var dateEpochDay by rememberSaveable { mutableStateOf((existing?.date?.toLocalDate() ?: LocalDate.now()).toEpochDay()) }
    var method by rememberSaveable { mutableStateOf(existing?.paymentMethod ?: "Card") }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val existingGoalId = existing?.linkedDepositId?.let { dep -> s.allDeposits.firstOrNull { it.id == dep }?.goalId }
    var goalId by rememberSaveable { mutableStateOf(existingGoalId ?: -1L) }

    val cats = if (type == TxType.EXPENSE) s.expenseCategories else s.incomeCategories
    val parsed = parseAmount(amount)
    val isSavings = type == TxType.EXPENSE && s.categoryMap[categoryId]?.name == com.moneytrack.app.data.SAVINGS_CATEGORY
    val canSave = parsed != null && cats.any { it.id == categoryId } && (!isSavings || s.goals.any { it.goal.id == goalId })

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Add transaction" else "Edit transaction") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TxType.EXPENSE to "Expense", TxType.INCOME to "Income").forEachIndexed { i, (t, label) ->
                    SegmentedButton(
                        selected = type == t,
                        onClick = { if (type != t) { type = t; categoryId = -1L } },
                        shape = SegmentedButtonDefaults.itemShape(index = i, count = 2),
                    ) { Text(label) }
                }
            }
            AmountField(amount, { amount = it }, "Amount", s.currency)

            Text("Category", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                cats.forEach { c ->
                    FilterChip(
                        selected = c.id == categoryId,
                        onClick = { categoryId = c.id },
                        label = { Text("${c.emoji} ${c.name}") },
                    )
                }
            }

            if (isSavings) {
                Text("Which savings?", style = MaterialTheme.typography.titleSmall)
                if (s.goals.isEmpty()) {
                    Text(
                        "You don't have any savings yet. Create one in the Savings tab first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    var open by remember { mutableStateOf(false) }
                    val sel = s.goals.firstOrNull { it.goal.id == goalId }
                    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
                        OutlinedTextField(
                            value = sel?.let { "${it.goal.emoji} ${it.goal.name}" } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            placeholder = { Text("Choose a savings pot") },
                            supportingText = if (sel != null) { { Text("Saved so far: " + com.moneytrack.app.util.formatMoney(sel.saved, s.currency)) } } else null,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                            s.goals.forEach { g ->
                                DropdownMenuItem(
                                    text = { Text("${g.goal.emoji} ${g.goal.name} · " + com.moneytrack.app.util.formatMoney(g.saved, s.currency, false)) },
                                    onClick = { goalId = g.goal.id; open = false },
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.CalendarMonth, null)
                Spacer(Modifier.padding(4.dp))
                Text(LocalDate.ofEpochDay(dateEpochDay).format(dayFormatter))
            }

            if (type == TxType.EXPENSE) {
                Text("Paid with", style = MaterialTheme.typography.titleSmall)
                val methodLabels = s.paymentMethods.map { it.display }.ifEmpty { PaymentMethods }
                androidx.compose.runtime.LaunchedEffect(methodLabels) {
                    if (existing == null && method !in methodLabels && methodLabels.isNotEmpty()) method = methodLabels.first()
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    methodLabels.forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(200) },
                label = { Text("Note (optional)") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    onSave(
                        Transaction(
                            id = existing?.id ?: 0,
                            amount = parsed!!,
                            type = type,
                            categoryId = categoryId,
                            note = note.trim(),
                            date = LocalDate.ofEpochDay(dateEpochDay).toEpochMillisNoon(),
                            paymentMethod = if (type == TxType.EXPENSE) method else "",
                            recurringId = existing?.recurringId,
                        ),
                        if (isSavings) goalId else null,
                    )
                    onBack()
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Save") }
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(dateEpochDay).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        dateEpochDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this transaction?") },
            confirmButton = { TextButton(onClick = { onDelete(existing); confirmDelete = false; onBack() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
