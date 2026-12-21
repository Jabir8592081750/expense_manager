package com.moneytrack.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneytrack.app.data.PendingSms
import com.moneytrack.app.data.Transaction
import com.moneytrack.app.data.TxType
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.theme.expenseColor
import com.moneytrack.app.ui.theme.incomeColor
import com.moneytrack.app.util.dayFormatter
import com.moneytrack.app.util.formatMoney
import com.moneytrack.app.util.toLocalDate

/** Guess a category from the merchant text so the user often just taps Save. */
private fun guessCategory(merchant: String, body: String, s: UiState, type: TxType): Long? {
    val t = (merchant + " " + body).lowercase()
    val rules = listOf(
        listOf("carrefour", "lulu", "spinneys", "choithrams", "union coop", "waitrose", "grocery", "supermarket", "hypermarket", "nesto", "viva") to "Groceries",
        listOf("enoc", "adnoc", "eppco", "emarat", "petrol", "fuel") to "Fuel",
        listOf("rta", "salik", "careem", "uber", "taxi", "metro", "nol", "parking") to "Transport",
        listOf("dewa", "sewa", "fewa", "addc", "empower", "electric", "water") to "Utilities (DEWA)",
        listOf("etisalat", "e&", "du ", "virgin mobile", "internet") to "Mobile & Internet",
        listOf("talabat", "deliveroo", "noon food", "zomato", "restaurant", "cafe", "coffee", "starbucks", "mcdonald", "kfc", "burger", "pizza") to "Food & Dining",
        listOf("amazon", "noon", "namshi", "shein", "ikea", "mall", "centrepoint", "max ", "h&m", "zara") to "Shopping",
        listOf("pharmacy", "aster", "hospital", "clinic", "medical", "life pharmacy") to "Health",
        listOf("vox", "reel cinema", "netflix", "spotify", "shahid", "osn", "playstation") to "Entertainment",
        listOf("emirates airline", "flydubai", "air arabia", "booking.com", "hotel", "airline") to "Travel",
        listOf("exchange", "remit", "western union", "al ansari", "lulu exchange") to "Family / Remittance",
        listOf("salary", "payroll", "wps") to "Salary",
    )
    val name = rules.firstOrNull { (keys, _) -> keys.any { it in t } }?.second ?: return null
    return s.categories.firstOrNull { it.name == name && it.type == type }?.id
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SmsReviewDialog(
    sms: PendingSms,
    position: Int,
    total: Int,
    s: UiState,
    onSave: (Transaction) -> Unit,
    onIgnore: () -> Unit,
    onDismiss: () -> Unit,
) {
    var type by remember(sms.id) { mutableStateOf(if (sms.isCredit) TxType.INCOME else TxType.EXPENSE) }
    var categoryId by remember(sms.id) { mutableStateOf(guessCategory(sms.merchant, sms.body, s, type) ?: -1L) }
    var method by remember(sms.id) { mutableStateOf(sms.method) }
    var note by remember(sms.id) { mutableStateOf(sms.merchant) }
    val cats = if (type == TxType.EXPENSE) s.expenseCategories else s.incomeCategories
    val cur = sms.currency.ifBlank { s.currency }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                if (total > 1) Text("$position of $total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    (if (type == TxType.INCOME) "+ " else "− ") + formatMoney(sms.amount, cur),
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (type == TxType.INCOME) incomeColor() else expenseColor(),
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    listOf(sms.merchant, sms.date.toLocalDate().format(dayFormatter)).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "${sms.sender}: ${sms.body}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(TxType.EXPENSE to "Expense", TxType.INCOME to "Income").forEachIndexed { i, (t, label) ->
                        SegmentedButton(
                            selected = type == t,
                            onClick = { if (type != t) { type = t; categoryId = guessCategory(sms.merchant, sms.body, s, t) ?: -1L } },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(label) }
                    }
                }
                Text("What was it for?", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cats.forEach { c ->
                        FilterChip(selected = c.id == categoryId, onClick = { categoryId = c.id }, label = { Text("${c.emoji} ${c.name}") })
                    }
                }
                if (type == TxType.EXPENSE) {
                    Text("How did you pay?", style = MaterialTheme.typography.titleSmall)
                    val methodLabels = s.paymentMethods.map { it.display }.ifEmpty { PaymentMethods }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        methodLabels.forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                }
                OutlinedTextField(note, { note = it.take(200) }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = cats.any { it.id == categoryId }, onClick = {
                onSave(
                    Transaction(
                        amount = sms.amount,
                        type = type,
                        categoryId = categoryId,
                        note = note.trim(),
                        date = sms.date,
                        paymentMethod = if (type == TxType.EXPENSE) method else "",
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onIgnore) { Text("Not a transaction") }
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        },
    )
}
