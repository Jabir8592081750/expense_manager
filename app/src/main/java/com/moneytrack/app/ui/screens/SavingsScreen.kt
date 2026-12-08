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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneytrack.app.data.SavingsDeposit
import com.moneytrack.app.data.SavingsGoal
import com.moneytrack.app.ui.GoalStatus
import com.moneytrack.app.ui.RemotePotStatus
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.components.AmountField
import com.moneytrack.app.ui.components.EmptyState
import com.moneytrack.app.ui.components.SectionCard
import com.moneytrack.app.ui.components.HeroCard
import com.moneytrack.app.ui.theme.HeroGradientAlt
import com.moneytrack.app.ui.theme.OnHero
import com.moneytrack.app.ui.theme.OnHeroMuted
import com.moneytrack.app.ui.theme.expenseColor
import com.moneytrack.app.ui.theme.incomeColor
import com.moneytrack.app.util.formatMoney
import com.moneytrack.app.util.parseAmount
import com.moneytrack.app.util.shortDayFormatter
import com.moneytrack.app.util.toEpochMillisNoon
import com.moneytrack.app.util.toLocalDate
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private sealed interface SavingsDialog {
    data class EditGoal(val goal: SavingsGoal?) : SavingsDialog
    data class Money(val goal: SavingsGoal, val withdraw: Boolean) : SavingsDialog
    data class ConfirmDelete(val goal: SavingsGoal) : SavingsDialog
}

@Composable
fun SavingsScreen(
    s: UiState,
    padding: PaddingValues,
    showAddGoal: Boolean,
    onAddGoalShown: () -> Unit,
    onSaveGoal: (SavingsGoal) -> Unit,
    onDeleteGoal: (SavingsGoal) -> Unit,
    onAddDeposit: (SavingsDeposit) -> Unit,
    onDeleteDeposit: (SavingsDeposit) -> Unit,
    onAddToFamilyPot: (RemotePotStatus, Double, String) -> Unit,
) {
    var familyAdd by remember { mutableStateOf<RemotePotStatus?>(null) }
    var dialog by remember { mutableStateOf<SavingsDialog?>(null) }
    var expanded by rememberSaveable { mutableStateOf<Long?>(null) }
    androidx.compose.runtime.LaunchedEffect(showAddGoal) {
        if (showAddGoal) { dialog = SavingsDialog.EditGoal(null); onAddGoalShown() }
    }
    val cur = s.currency

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            HeroCard(brush = HeroGradientAlt) {
                Text("TOTAL SAVINGS", style = MaterialTheme.typography.labelMedium, color = OnHeroMuted)
                Spacer(Modifier.height(6.dp))
                Text(formatMoney(s.totalSaved, cur), style = MaterialTheme.typography.displaySmall, color = OnHero, maxLines = 1)
                val withTarget = s.goals.filter { it.goal.target > 0 }
                val target = withTarget.sumOf { it.goal.target }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (target > 0) "${s.goals.size} savings · ${(withTarget.sumOf { it.saved } / target * 100).toInt()}% of targets reached"
                    else "${s.goals.size} savings",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnHeroMuted,
                )
            }
        }
        if (s.goals.isEmpty()) {
            item { EmptyState("🐷", "No savings yet", "Tap New savings to create one, like Home or Emergency fund, then add money to it any time.") }
        }
        items(s.goals, key = { it.goal.id }) { g ->
            GoalCard(
                g, cur, expanded == g.goal.id,
                onToggle = { expanded = if (expanded == g.goal.id) null else g.goal.id },
                onAdd = { dialog = SavingsDialog.Money(g.goal, false) },
                onWithdraw = { dialog = SavingsDialog.Money(g.goal, true) },
                onEdit = { dialog = SavingsDialog.EditGoal(g.goal) },
                onDelete = { dialog = SavingsDialog.ConfirmDelete(g.goal) },
                onDeleteDeposit = onDeleteDeposit,
            )
        }
        if (s.familyPots.isNotEmpty()) {
            item { Text("From your family", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            items(s.familyPots, key = { "f" + it.member.id + it.pot.uid }) { fp ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fp.pot.emoji, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(fp.pot.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                (if (fp.pot.shared) "Shared by " else "") + fp.member.name +
                                    (if (fp.pot.target > 0) " · ${formatMoney(fp.saved, cur, false)} of ${formatMoney(fp.pot.target, cur, false)}" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(formatMoney(fp.saved, cur, false), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (fp.pot.target > 0) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { fp.fraction },
                            modifier = Modifier.fillMaxWidth().height(10.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (fp.pot.shared) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { familyAdd = fp }) { Text("Add money") }
                            Spacer(Modifier.width(12.dp))
                            if (fp.mine != 0.0) Text("You added ${formatMoney(fp.mine, cur, false)}", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Text("View only. ${fp.member.name} can mark it as shared to let you add money.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    familyAdd?.let { fp ->
        var amount by remember(fp.pot.uid) { mutableStateOf("") }
        var note by remember(fp.pot.uid) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { familyAdd = null },
            title = { Text("Add to ${fp.pot.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AmountField(amount, { amount = it }, "Amount", cur)
                    OutlinedTextField(note, { note = it.take(80) }, label = { Text("Note (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = parseAmount(amount) != null, onClick = {
                    onAddToFamilyPot(fp, parseAmount(amount)!!, note.trim()); familyAdd = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { familyAdd = null }) { Text("Cancel") } },
        )
    }

    when (val d = dialog) {
        is SavingsDialog.EditGoal -> GoalDialog(d.goal, cur, s.family.joined, onDismiss = { dialog = null }) { onSaveGoal(it); dialog = null }
        is SavingsDialog.Money -> MoneyDialog(d.goal, d.withdraw, cur, onDismiss = { dialog = null }) { onAddDeposit(it); dialog = null }
        is SavingsDialog.ConfirmDelete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Delete \"${d.goal.name}\"?") },
            text = { Text("This removes it and all its deposit history.") },
            confirmButton = { TextButton(onClick = { onDeleteGoal(d.goal); dialog = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
        null -> {}
    }
}

@Composable
private fun GoalCard(
    g: GoalStatus,
    cur: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAdd: () -> Unit,
    onWithdraw: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDeleteDeposit: (SavingsDeposit) -> Unit,
) {
    val hasTarget = g.goal.target > 0
    SectionCard(Modifier.clickable(onClick = onToggle)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(g.goal.emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(g.goal.name + if (g.goal.shared) "  · Shared" else "", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (hasTarget) "${formatMoney(g.saved, cur, false)} of ${formatMoney(g.goal.target, cur, false)}" else "No target · ${g.deposits.size} entries",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (hasTarget) Text("${(g.fraction * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            else Text(formatMoney(g.saved, cur, false), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (hasTarget) {
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { g.fraction },
            modifier = Modifier.fillMaxWidth().height(10.dp),
            color = if (g.fraction >= 1f) incomeColor() else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
        )
        }
        val remaining = g.goal.target - g.saved
        g.goal.deadline?.let { dl ->
            val months = ChronoUnit.MONTHS.between(LocalDate.now().withDayOfMonth(1), dl.toLocalDate().withDayOfMonth(1))
            Spacer(Modifier.height(6.dp))
            val text = when {
                remaining <= 0 -> "Goal reached! 🎉"
                months <= 0 -> "Target date reached · ${formatMoney(remaining, cur, false)} still to go"
                else -> "Save ${formatMoney(remaining / months, cur, false)}/month to reach it by ${dl.toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("MMM yyyy"))}"
            }
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } ?: run {
            if (hasTarget && remaining <= 0) { Spacer(Modifier.height(6.dp)); Text("Goal reached! 🎉", style = MaterialTheme.typography.bodySmall) }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAdd, modifier = Modifier.weight(1f)) { Text("Add money") }
            OutlinedButton(onClick = onWithdraw, modifier = Modifier.weight(1f), enabled = g.saved > 0) { Text("Withdraw") }
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            Row {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onDelete) { Text("Delete", color = expenseColor()) }
            }
            g.familyDeposits.take(20).forEach { d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.date.toLocalDate().format(shortDayFormatter), Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall)
                    Text("${d.memberName}${if (d.note.isNotBlank()) " · " + d.note else ""}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    Text((if (d.amount >= 0) "+" else "") + formatMoney(d.amount, cur), style = MaterialTheme.typography.bodySmall,
                        color = if (d.amount >= 0) incomeColor() else expenseColor())
                }
            }
            if (g.deposits.isNotEmpty()) {
                HorizontalDivider()
                g.deposits.take(20).forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(d.date.toLocalDate().format(shortDayFormatter), Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall)
                        Text(d.note, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        Text(
                            (if (d.amount >= 0) "+" else "") + formatMoney(d.amount, cur),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (d.amount >= 0) incomeColor() else expenseColor(),
                        )
                        IconButton(onClick = { onDeleteDeposit(d) }) { Icon(Icons.Default.Close, "Delete entry") }
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalDialog(goal: SavingsGoal?, cur: String, familyJoined: Boolean, onDismiss: () -> Unit, onSave: (SavingsGoal) -> Unit) {
    var name by remember { mutableStateOf(goal?.name ?: "") }
    var emoji by remember { mutableStateOf(goal?.emoji ?: "🏠") }
    var target by remember { mutableStateOf(goal?.target?.takeIf { it > 0 }?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    var months by remember {
        mutableStateOf(goal?.deadline?.let { ChronoUnit.MONTHS.between(LocalDate.now(), it.toLocalDate()).coerceAtLeast(0).toString() } ?: "")
    }
    var shared by remember { mutableStateOf(goal?.shared ?: false) }
    val presets = listOf("🏠", "🛟", "✈️", "🚗", "💍", "🎓", "📱", "🕋", "🎁", "🎯")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (goal == null) "New savings" else "Edit savings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    presets.forEach { e ->
                        Text(
                            e,
                            Modifier.clickable { emoji = e }.padding(2.dp),
                            style = if (e == emoji) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name, e.g. Home") }, singleLine = true)
                AmountField(target, { target = it }, "Target (optional)", cur)
                OutlinedTextField(
                    months,
                    { v -> if (v.length <= 3 && v.all { it.isDigit() }) months = v },
                    label = { Text("Months to reach it (optional)") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                )
                if (familyJoined) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Shared with family")
                            Text("Family members can add money too", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        androidx.compose.material3.Switch(checked = shared, onCheckedChange = { shared = it })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && (target.isBlank() || parseAmount(target) != null), onClick = {
                val m = months.toIntOrNull()?.takeIf { it > 0 }
                onSave(
                    SavingsGoal(
                        id = goal?.id ?: 0,
                        name = name.trim(),
                        emoji = emoji,
                        target = parseAmount(target) ?: 0.0,
                        deadline = if (parseAmount(target) != null) m?.let { LocalDate.now().plusMonths(it.toLong()).toEpochMillisNoon() } else null,
                        createdAt = goal?.createdAt ?: System.currentTimeMillis(),
                        shared = shared,
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MoneyDialog(goal: SavingsGoal, withdraw: Boolean, cur: String, onDismiss: () -> Unit, onSave: (SavingsDeposit) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (withdraw) "Withdraw from ${goal.name}" else "Add to ${goal.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AmountField(amount, { amount = it }, "Amount", cur)
                OutlinedTextField(note, { note = it.take(80) }, label = { Text("Note (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = parseAmount(amount) != null, onClick = {
                val a = parseAmount(amount)!!
                onSave(SavingsDeposit(goalId = goal.id, amount = if (withdraw) -a else a, date = LocalDate.now().toEpochMillisNoon(), note = note.trim()))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
