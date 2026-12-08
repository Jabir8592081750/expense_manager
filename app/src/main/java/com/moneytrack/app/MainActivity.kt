package com.moneytrack.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.moneytrack.app.data.TxType
import com.moneytrack.app.ui.MainViewModel
import com.moneytrack.app.ui.screens.BudgetsScreen
import com.moneytrack.app.ui.screens.EditTransactionScreen
import com.moneytrack.app.ui.screens.HomeScreen
import com.moneytrack.app.ui.screens.SavingsScreen
import com.moneytrack.app.ui.screens.SettingsScreen
import com.moneytrack.app.ui.screens.TransactionsScreen
import com.moneytrack.app.ui.theme.MoneyTheme
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MoneyTheme {
                Surface(Modifier.fillMaxSize()) { App() }
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val title: String)

private val Tabs = listOf(
    Tab("home", "Home", Icons.Default.Home, "Money Tracker"),
    Tab("history", "History", Icons.Default.History, "Transactions"),
    Tab("budgets", "Budgets", Icons.Default.PieChart, "Budgets"),
    Tab("savings", "Savings", Icons.Default.Savings, "Savings goals"),
    Tab("settings", "Settings", Icons.Default.Settings, "Settings"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: MainViewModel = viewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tab = Tabs.firstOrNull { it.route == route }
    val ctx = LocalContext.current
    var addGoalRequest by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri) { ok ->
            Toast.makeText(ctx, if (ok) "Exported" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }

    fun go(r: String) = nav.navigate(r) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    val editTx: (Long) -> Unit = { id -> nav.navigate("tx?id=$id") }

    Scaffold(
        topBar = { if (tab != null) TopAppBar(title = { Text(tab.title) }) },
        bottomBar = {
            if (tab != null) NavigationBar {
                Tabs.forEach { t ->
                    NavigationBarItem(
                        selected = t.route == route,
                        onClick = { go(t.route) },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            when (route) {
                "home", "history" -> ExtendedFloatingActionButton(
                    onClick = { nav.navigate("tx?type=EXPENSE") },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("Add") },
                )
                "savings" -> ExtendedFloatingActionButton(
                    onClick = { addGoalRequest = true },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("New goal") },
                )
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "home") {
            composable("home") {
                HomeScreen(s, pad, { vm.shiftPeriod(-1) }, { vm.shiftPeriod(1) }, vm::resetPeriod, editTx, { go("history") }, { go("budgets") })
            }
            composable("history") {
                TransactionsScreen(s, pad, { vm.shiftPeriod(-1) }, { vm.shiftPeriod(1) }, vm::resetPeriod, editTx)
            }
            composable("budgets") {
                BudgetsScreen(s, pad, { vm.shiftPeriod(-1) }, { vm.shiftPeriod(1) }, vm::resetPeriod, vm::setBudget, vm::removeBudget)
            }
            composable("savings") {
                SavingsScreen(
                    s, pad, addGoalRequest, { addGoalRequest = false },
                    vm::saveGoal, vm::deleteGoal, vm::addDeposit, vm::deleteDeposit,
                )
            }
            composable("settings") {
                SettingsScreen(
                    s, pad,
                    onCurrency = vm.prefs::setCurrency,
                    onStartDay = vm.prefs::setMonthStartDay,
                    onSaveCategory = vm::saveCategory,
                    onDeleteCategory = { c ->
                        vm.deleteCategory(c) { ok ->
                            if (!ok) Toast.makeText(ctx, "Can't delete: some transactions use this category", Toast.LENGTH_LONG).show()
                        }
                    },
                    onExport = { exportLauncher.launch("money-tracker-${LocalDate.now()}.csv") },
                )
            }
            composable(
                "tx?id={id}&type={type}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("type") { type = NavType.StringType; defaultValue = "EXPENSE" },
                ),
            ) { e ->
                val id = e.arguments?.getLong("id")?.takeIf { it > 0 }
                val type = runCatching { TxType.valueOf(e.arguments?.getString("type") ?: "EXPENSE") }.getOrDefault(TxType.EXPENSE)
                EditTransactionScreen(s, id, type, vm::saveTransaction, vm::deleteTransaction, onBack = { nav.popBackStack() })
            }
        }
    }
}
