package com.moneytrack.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneytrack.app.data.TxType
import com.moneytrack.app.ui.UiState
import com.moneytrack.app.ui.components.EmptyState
import com.moneytrack.app.ui.components.PeriodSwitcher
import com.moneytrack.app.ui.components.TransactionRow
import com.moneytrack.app.ui.theme.expenseColor
import com.moneytrack.app.ui.theme.incomeColor
import com.moneytrack.app.util.dayFormatter
import com.moneytrack.app.util.formatMoney
import com.moneytrack.app.util.toLocalDate

@Composable
fun TransactionsScreen(
    s: UiState,
    padding: PaddingValues,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReset: () -> Unit,
    onEditTx: (Long) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<String?>(null) } // null, EXPENSE, INCOME
    val q = query.trim().lowercase()
    val list = remember(s.periodTransactions, s.categoryMap, q, filter) {
        s.periodTransactions.filter { t ->
            (filter == null || t.type.name == filter) &&
                (q.isEmpty() || t.note.lowercase().contains(q) ||
                    (s.categoryMap[t.categoryId]?.name?.lowercase()?.contains(q) == true) ||
                    t.paymentMethod.lowercase().contains(q))
        }
    }
    val grouped = remember(list) { list.groupBy { it.date.toLocalDate() }.toSortedMap(compareByDescending<java.time.LocalDate> { it }) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 88.dp),
    ) {
        item { PeriodSwitcher(s.period, s.periodOffset < 0, onPrev, onNext, onReset) }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search notes or categories") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All") })
                FilterChip(selected = filter == TxType.EXPENSE.name, onClick = { filter = TxType.EXPENSE.name }, label = { Text("Expenses") })
                FilterChip(selected = filter == TxType.INCOME.name, onClick = { filter = TxType.INCOME.name }, label = { Text("Income") })
            }
        }
        if (list.isEmpty()) {
            item { EmptyState("🔍", "No transactions", "Nothing matches for this month.") }
        }
        grouped.forEach { (day, txs) ->
            item(key = "h$day") {
                val net = txs.sumOf { if (it.type == TxType.INCOME) it.amount else -it.amount }
                Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(day.format(dayFormatter), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                    Text(
                        formatMoney(net, s.currency),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (net >= 0) incomeColor() else expenseColor(),
                    )
                }
                HorizontalDivider()
            }
            items(txs, key = { it.id }) { t ->
                TransactionRow(t, s.categoryMap[t.categoryId], s.currency) { onEditTx(t.id) }
            }
        }
    }
}
