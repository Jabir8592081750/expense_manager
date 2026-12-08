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
import com.moneytrack.app.data.TxType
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
    onExport: () -> Unit,
) {
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "General") {
                ListItem(
                    headlineContent = { Text("Currency") },
                    supportingContent = { Text(s.currency) },
                    modifier = Modifier.clickable { dialog = SettingsDialog.Currency },
                )
                ListItem(
                    headlineContent = { Text("Month starts on") },
                    supportingContent = {
                        Text(if (s.monthStartDay == 1) "1st (calendar month)" else "Day ${s.monthStartDay} of each month (e.g. salary day)")
                    },
                    modifier = Modifier.clickable { dialog = SettingsDialog.StartDay },
                )
                ListItem(
                    headlineContent = { Text("Export to CSV") },
                    supportingContent = { Text("Save all transactions and savings as a spreadsheet file") },
                    leadingContent = { Icon(Icons.Default.FileDownload, null) },
                    modifier = Modifier.clickable(onClick = onExport),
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
        null -> {}
    }
}
