package com.moneytrack.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneytrack.app.data.Category
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.components.AmountField
import com.moneytrack.app.ui.components.CategoryBadge
import com.moneytrack.app.ui.components.EmptyState
import com.moneytrack.app.ui.components.LabeledValue
import com.moneytrack.app.ui.components.PeriodSwitcher
import com.moneytrack.app.ui.components.SectionCard
import com.moneytrack.app.ui.components.progressColor
import com.moneytrack.app.ui.theme.WarnAmber
import com.moneytrack.app.ui.theme.expenseColor
import com.moneytrack.app.ui.theme.incomeColor
import com.moneytrack.app.util.formatMoney
import com.moneytrack.app.util.parseAmount

@Composable
fun BudgetsScreen(
    s: UiState,
    padding: PaddingValues,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReset: () -> Unit,
    onSetBudget: (Long, Double) -> Unit,
    onRemoveBudget: (Long) -> Unit,
) {
    var editing by remember { mutableStateOf<Category?>(null) }
    val cur = s.currency
    val budgetedIds = s.budgets.map { it.category.id }.toSet()
    val unbudgeted = s.expenseCategories.filter { it.id !in budgetedIds }
    val spentByCat = s.byCategory.associate { it.category.id to it.total }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PeriodSwitcher(s.period, s.periodOffset < 0, onPrev, onNext, onReset) }
        item {
            SectionCard(title = "Monthly plan") {
                val spent = s.budgets.sumOf { it.spent }
                Row {
                    LabeledValue("Budgeted", formatMoney(s.totalBudget, cur, false), modifier = Modifier.weight(1f))
                    LabeledValue("Spent", formatMoney(spent, cur, false), expenseColor(), Modifier.weight(1f))
                    val left = s.totalBudget - spent
                    LabeledValue("Left", formatMoney(left, cur, false), if (left < 0) expenseColor() else incomeColor(), Modifier.weight(1f))
                }
                if (s.income > 0) {
                    Spacer(Modifier.height(8.dp))
                    val unplanned = s.income - s.totalBudget
                    Text(
                        if (unplanned >= 0) "Income this month leaves ${formatMoney(unplanned, cur, false)} unbudgeted, which you can move to savings."
                        else "Your budgets are ${formatMoney(-unplanned, cur, false)} more than this month's income.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (s.budgets.isEmpty()) {
            item { EmptyState("🎯", "No budgets yet", "Pick a category below and set a monthly limit. It repeats every month.") }
        }
        items(s.budgets, key = { "b" + it.category.id }) { b ->
            SectionCard(Modifier.clickable { editing = b.category }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(b.category)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.category.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            "${formatMoney(b.spent, cur, false)} of ${formatMoney(b.limit, cur, false)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        if (b.remaining >= 0) "${formatMoney(b.remaining, cur, false)} left" else "${formatMoney(-b.remaining, cur, false)} over",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (b.remaining >= 0) MaterialTheme.colorScheme.onSurface else expenseColor(),
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { b.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = progressColor(b.fraction, MaterialTheme.colorScheme.primary, WarnAmber, expenseColor()),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                )
            }
        }
        if (unbudgeted.isNotEmpty()) {
            item {
                Text("Add a budget", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            }
            items(unbudgeted, key = { "u" + it.id }) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { editing = c }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryBadge(c, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name)
                        val sp = spentByCat[c.id]
                        if (sp != null) Text("Spent ${formatMoney(sp, cur, false)} this month", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.Add, "Set budget", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    editing?.let { c ->
        val current = s.budgets.firstOrNull { it.category.id == c.id }?.limit
        var text by remember(c.id) { mutableStateOf(current?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("${c.emoji} ${c.name}") },
            text = {
                Column {
                    Text("Monthly limit", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    AmountField(text, { text = it }, "Limit", cur)
                }
            },
            confirmButton = {
                TextButton(enabled = parseAmount(text) != null, onClick = {
                    parseAmount(text)?.let { onSetBudget(c.id, it) }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (current != null) TextButton(onClick = { onRemoveBudget(c.id); editing = null }) { Text("Remove") }
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            },
        )
    }
}
