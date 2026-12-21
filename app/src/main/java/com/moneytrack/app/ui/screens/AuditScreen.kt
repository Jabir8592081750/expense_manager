package com.moneytrack.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneytrack.app.data.PaymentMethod
import com.moneytrack.app.ui.CardAuditStatus
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.components.AmountField
import com.moneytrack.app.ui.components.EmptyState
import com.moneytrack.app.ui.components.LabeledValue
import com.moneytrack.app.ui.components.PeriodSwitcher
import com.moneytrack.app.ui.components.SectionCard
import com.moneytrack.app.util.formatMoney
import com.moneytrack.app.util.parseAmount

/** Over-budget values are shown in this yellow. */
val OverYellow = Color(0xFFFFD600)

@Composable
fun AuditScreen(
    s: UiState,
    padding: PaddingValues,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReset: () -> Unit,
    onSetCardBudget: (Long, Double) -> Unit,
    onRemoveCardBudget: (Long) -> Unit,
) {
    var editing by remember { mutableStateOf<PaymentMethod?>(null) }
    val cur = s.currency
    val audit = s.cardAudit
    val totalSpent = audit.sumOf { it.spent }
    val totalBudget = audit.mapNotNull { it.limit }.sum()
    val overCount = audit.count { it.over }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PeriodSwitcher(s.period, s.periodOffset < 0, onPrev, onNext, onReset) }
        item {
            SectionCard(title = "Card audit") {
                Row {
                    LabeledValue("Spent", formatMoney(totalSpent, cur, false), modifier = Modifier.weight(1f))
                    LabeledValue("Budgeted", formatMoney(totalBudget, cur, false), modifier = Modifier.weight(1f))
                    LabeledValue(
                        "Over budget",
                        overCount.toString(),
                        color = if (overCount > 0) OverYellow else Color.Unspecified,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Set a monthly limit on each card. Any card over its limit is shown in yellow. Add or edit cards in Settings › Payment methods.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (audit.isEmpty()) {
            item { EmptyState("💳", "No payment methods", "Add your cards in Settings › Payment methods, then set a monthly limit here.") }
        }
        items(audit, key = { it.method.id }) { a ->
            SectionCard(Modifier.clickable { editing = a.method }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).background(Color(a.method.color).copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                        Text(if (a.method.last4.isNotBlank()) "••${a.method.last4.takeLast(2)}" else "💳", style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.method.display, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            if (a.limit != null) "${formatMoney(a.spent, cur, false)} of ${formatMoney(a.limit, cur, false)}"
                            else "${formatMoney(a.spent, cur, false)} · tap to set a limit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        formatMoney(a.spent, cur, false),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (a.over) OverYellow else Color.Unspecified,
                    )
                }
                if (a.limit != null) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { a.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = if (a.over) OverYellow else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                    )
                }
            }
        }
    }

    editing?.let { m ->
        val current = s.cardAudit.firstOrNull { it.method.id == m.id }?.limit
        var text by remember(m.id) { mutableStateOf(current?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(m.display) },
            text = {
                Column {
                    Text("Monthly limit", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    AmountField(text, { text = it }, "Limit", cur)
                }
            },
            confirmButton = {
                TextButton(enabled = parseAmount(text) != null, onClick = {
                    parseAmount(text)?.let { onSetCardBudget(m.id, it) }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (current != null) TextButton(onClick = { onRemoveCardBudget(m.id); editing = null }) { Text("Remove") }
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            },
        )
    }
}
