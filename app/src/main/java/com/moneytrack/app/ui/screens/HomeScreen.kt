package com.moneytrack.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import com.moneytrack.app.ui.components.HeroCard
import com.moneytrack.app.ui.theme.HeroExpense
import com.moneytrack.app.ui.theme.HeroIncome
import com.moneytrack.app.ui.theme.OnHero
import com.moneytrack.app.ui.theme.OnHeroMuted
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.StrokeCap
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.components.BarGroup
import com.moneytrack.app.ui.components.DonutChart
import com.moneytrack.app.ui.components.EmptyState
import com.moneytrack.app.ui.components.GroupedBarChart
import com.moneytrack.app.ui.components.LabeledValue
import com.moneytrack.app.ui.components.PeriodSwitcher
import com.moneytrack.app.ui.components.SectionCard
import com.moneytrack.app.ui.components.Slice
import com.moneytrack.app.ui.components.TransactionRow
import com.moneytrack.app.ui.components.progressColor
import com.moneytrack.app.ui.theme.WarnAmber
import com.moneytrack.app.ui.theme.expenseColor
import com.moneytrack.app.ui.theme.incomeColor
import com.moneytrack.app.util.formatMoney
import java.time.LocalDate

@Composable
fun HomeScreen(
    s: UiState,
    padding: PaddingValues,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReset: () -> Unit,
    onEditTx: (Long) -> Unit,
    onSeeAll: () -> Unit,
    onOpenBudgets: () -> Unit,
    userName: String,
    pendingSmsCount: Int,
    onReviewSms: () -> Unit,
    onAddExpense: () -> Unit,
    onAddIncome: () -> Unit,
    onOpenFamily: () -> Unit,
    onOpenRecurring: () -> Unit,
) {
    val cur = s.currency
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PeriodSwitcher(s.period, s.periodOffset < 0, onPrev, onNext, onReset) }

        item {
            val hour = java.time.LocalTime.now().hour
            val greet = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
            Text(
                if (userName.isNotBlank()) "$greet, ${userName.substringBefore(' ')}" else greet,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        item {
            HeroCard {
                Text("BALANCE · ${s.period.label().uppercase()}", style = MaterialTheme.typography.labelMedium, color = OnHeroMuted)
                Spacer(Modifier.height(6.dp))
                Text(
                    formatMoney(s.balance, cur),
                    style = MaterialTheme.typography.displaySmall,
                    color = OnHero,
                    maxLines = 1,
                )
                Spacer(Modifier.height(18.dp))
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("↓ Income", style = MaterialTheme.typography.labelMedium, color = OnHeroMuted)
                        Text(formatMoney(s.income, cur), style = MaterialTheme.typography.titleMedium, color = HeroIncome, maxLines = 1)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("↑ Spent", style = MaterialTheme.typography.labelMedium, color = OnHeroMuted)
                        Text(formatMoney(s.expense, cur), style = MaterialTheme.typography.titleMedium, color = HeroExpense, maxLines = 1)
                    }
                }
                if (s.totalSaved != 0.0) {
                    Spacer(Modifier.height(10.dp))
                    Text("Savings  ${formatMoney(s.totalSaved, cur)}", style = MaterialTheme.typography.labelLarge, color = OnHero)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onAddExpense,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    ) { Text("− Expense", fontWeight = FontWeight.SemiBold) }
                    OutlinedButton(
                        onClick = onAddIncome,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    ) { Text("+ Income", fontWeight = FontWeight.SemiBold) }
                }
            }
        }

        if (s.periodOffset == 0) {
            item { UpcomingPaymentsCard(s, onOpenRecurring) }
        }

        if (s.family.joined && s.familyPeriod.size > 1) {
            item {
                SectionCard(Modifier.clickable(onClick = onOpenFamily), title = "Family · ${s.family.household?.name ?: ""}") {
                    s.familyPeriod.forEach { m ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (m.isMe) "${m.name} (you)" else m.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (m.sharing || m.isMe) "spent ${formatMoney(m.expense, cur, false)}" else "not sharing",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (m.sharing || m.isMe) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (pendingSmsCount > 0) {
            item {
                SectionCard(Modifier.clickable(onClick = onReviewSms)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("💬", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (pendingSmsCount == 1) "1 bank SMS to review" else "$pendingSmsCount bank SMS to review",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text("Tap to pick the category and payment type", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Review", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        if (s.totalBudget > 0) {
            item {
                val frac = (s.budgets.sumOf { it.spent } / s.totalBudget).toFloat()
                val spentInBudgeted = s.budgets.sumOf { it.spent }
                val left = s.totalBudget - spentInBudgeted
                val today = LocalDate.now()
                val daysLeft = if (s.periodOffset == 0) (s.period.endExclusive.toEpochDay() - today.toEpochDay()).toInt() else 0
                SectionCard(title = "Budget", action = { TextButton(onClick = onOpenBudgets) { Text("Details") } }) {
                    Text(
                        "${formatMoney(spentInBudgeted, cur, false)} of ${formatMoney(s.totalBudget, cur, false)}",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { frac.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        color = progressColor(frac, MaterialTheme.colorScheme.primary, WarnAmber, expenseColor()),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                    )
                    Spacer(Modifier.height(8.dp))
                    val msg = when {
                        left < 0 -> "Over budget by ${formatMoney(-left, cur)}"
                        daysLeft > 0 -> "${formatMoney(left, cur)} left · about ${formatMoney(left / daysLeft, cur, false)}/day for $daysLeft days"
                        else -> "${formatMoney(left, cur)} left"
                    }
                    Text(msg, style = MaterialTheme.typography.bodyMedium, color = if (left < 0) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            SectionCard(title = "Where your money went") {
                if (s.byCategory.isEmpty()) {
                    Text("No expenses in this period yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DonutChart(
                            slices = s.byCategory.map { Slice(Color(it.category.color), it.total) },
                            size = 140.dp,
                            thickness = 22.dp,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Spent", style = MaterialTheme.typography.labelSmall)
                                Text(formatMoney(s.expense, "", false).trim(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            s.byCategory.take(6).forEach { ct ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(10.dp).background(Color(ct.category.color), CircleShape))
                                    Spacer(Modifier.width(6.dp))
                                    Text(ct.category.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${(ct.total / s.expense * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (s.byCategory.size > 6) {
                                Text("+${s.byCategory.size - 6} more", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "Last 6 months") {
                GroupedBarChart(
                    groups = s.trend.map { BarGroup(it.period.shortLabel(), it.income, it.expense) },
                    colorA = incomeColor(),
                    colorB = expenseColor(),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Legend(incomeColor(), "Income")
                    Legend(expenseColor(), "Expenses")
                }
            }
        }

        item {
            SectionCard(title = "Recent", action = { TextButton(onClick = onSeeAll) { Text("See all") } }) {
                if (s.periodTransactions.isEmpty()) {
                    EmptyState("🧾", "Nothing here yet", "Tap + to add your first expense or income.")
                } else {
                    s.periodTransactions.take(6).forEach { t ->
                        TransactionRow(t, s.categoryMap[t.categoryId], cur) { onEditTx(t.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
